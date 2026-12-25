package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.land.LandNames;
import dev.neoplex.core.land.LandRules;
import dev.neoplex.core.land.Plots;
import dev.neoplex.core.opac.Opac;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import xaero.pac.common.server.player.config.PlayerConfig;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** The Land tab: a map of the chunks around you, what this one is, and buttons to buy, name or give it up. */
final class LandMenu {
    /** Claims sent for this many chunks around the map's centre; the client shows any part of it, zoomed and dragged. */
    static final int GRID = 64;
    /** The map can look this far from where you stand, in chunks. */
    static final int REACH = 256;

    static List<Row> rows(ServerPlayer p, PlayerRecord r, String page) {
        var server = p.getServer();
        var level = p.serverLevel();
        var eco = Economies.get();
        UUID me = p.getUUID();
        List<Row> land = new ArrayList<>();
        int owned = Opac.ownedChunks(server, me);
        land.add(Row.heading("Land", "You Own " + owned + (owned == 1 ? " Chunk" : " Chunks"), WHITE));

        // page: "c=x,z;s=x,z,x,z,..." centre of the map and the chunks picked on it
        ChunkPos cp = p.chunkPosition();
        int cx = cp.x, cz = cp.z;
        List<long[]> picked = new ArrayList<>();
        for (String part : page.split(";")) {
            if (part.startsWith("c=")) {
                String[] v = part.substring(2).split(",");
                try { cx = Integer.parseInt(v[0]); cz = Integer.parseInt(v[1]); } catch (Exception ignored) {}
            } else if (part.startsWith("s=")) {
                String[] v = part.substring(2).split(",");
                for (int i = 0; i + 1 < v.length && picked.size() < 256; i += 2)
                    try { picked.add(new long[] {Integer.parseInt(v[i]), Integer.parseInt(v[i + 1])}); } catch (Exception ignored) {}
            }
        }
        cx = Math.max(cp.x - REACH, Math.min(cp.x + REACH, cx));
        cz = Math.max(cp.z - REACH, Math.min(cp.z + REACH, cz));

        // The map: one character per chunk, one character per land (owner + its named sub-claim), 'r' unclaimed.
        // After a newline, one line per land: char, kind (m yours, g government, o someone else's), colour, name, owner, chunks.
        var claims = Opac.api(server).getServerClaimsManager();
        var dim = level.dimension().location();
        int ox = cx - GRID / 2, oz = cz - GRID / 2;
        StringBuilder cells = new StringBuilder(GRID * (GRID + 1) + 32);
        cells.append(ox).append(',').append(oz).append(';');
        Map<String, Character> landChar = new LinkedHashMap<>();
        var myParty = Opac.api(server).getPartyManager().getPartyByMember(me);
        StringBuilder table = new StringBuilder();
        for (int z = 0; z < GRID; z++) {
            if (z > 0) cells.append('/');
            for (int x = 0; x < GRID; x++) {
                var c = claims.get(dim, ox + x, oz + z);
                UUID o = c == null ? null : c.getPlayerId();
                if (o == null) { cells.append('r'); continue; }
                String key = o + "#" + c.getSubConfigIndex();
                Character ch = landChar.get(key);
                if (ch == null) {
                    ch = (char) (0x100 + landChar.size());
                    landChar.put(key, ch);
                    boolean gov = PlayerConfig.SERVER_CLAIM_UUID.equals(o);
                    boolean mate = !o.equals(me) && !gov && myParty != null && myParty.getMemberInfo(o) != null;
                    char kind = o.equals(me) ? 'm' : gov ? 'g' : mate ? 't' : 'o';
                    int rgb = gov ? dev.neoplex.core.land.MapColors.GOVERNMENT : o.equals(me) ? dev.neoplex.core.land.MapColors.rgb(server, o)
                            : mate ? dev.neoplex.core.land.MapColors.teamRgb(server, myParty.getId()) : dev.neoplex.core.land.MapColors.shownRgb(server, o);
                    String who = o.equals(me) ? "You" : gov ? "The Government" : LandNames.owner(server, o);
                    table.append('\n').append(ch).append('\t').append(kind).append('\t').append(Integer.toHexString(rgb)).append('\t')
                            .append(clean(LandNames.name(server, c))).append('\t').append(clean(who)).append('\t').append(chunks(claims, o, dim, c.getSubConfigIndex()));
                }
                cells.append(ch);
            }
        }
        cells.append(table);
        // legend: your colour | your party's colour (empty if none) | "Faction" or "Gang" | 1 if you may change the party's colour
        String legend = Integer.toHexString(dev.neoplex.core.land.MapColors.rgb(server, me)) + "|"
                + (myParty == null ? "" : Integer.toHexString(dev.neoplex.core.land.MapColors.teamRgb(server, myParty.getId()))) + "|"
                + dev.neoplex.core.land.MapColors.teamWord(server, me) + "|" + (dev.neoplex.core.land.MapColors.canEditTeam(p) ? "1" : "0");
        land.add(Row.map(cells.toString(), legend));
        long bank = eco.bank(me);

        if (!picked.isEmpty()) {
            Plots.PICKED.put(me, picked);
            List<long[]> toBuy = new ArrayList<>(), toGive = new ArrayList<>();
            for (long[] c : picked) {
                var cl = claims.get(dim, (int) c[0], (int) c[1]);
                if (cl == null) toBuy.add(c);
                else if (me.equals(cl.getPlayerId())) toGive.add(c);
            }
            land.add(Row.section("Picked on the Map: " + picked.size() + (picked.size() == 1 ? " Chunk" : " Chunks")));
            if (!toBuy.isEmpty()) {
                Plots.Quote q = Plots.quote(p, toBuy);
                String n = toBuy.size() + (toBuy.size() == 1 ? " Chunk" : " Chunks");
                if (q.error() == null) { // the Buy button carries the price, so it sits right under the heading
                    int looted = 0;
                    for (long[] c : toBuy) if (LandRules.hasUnopenedLoot(level, (int) c[0], (int) c[1])) looted++;
                    if (looted > 0) land.add(Row.note("Includes " + AdminMenu.trim(dev.neoplex.core.Config.LAND_LOOT_MULTIPLIER.get()) + "× the price for " + looted + (looted == 1 ? " chunk" : " chunks") + " with unopened chests."));
                    String body = "You pay " + Economies.fmt(q.total()) + " from your bank (" + Economies.fmt(bank) + " → " + Economies.fmt(bank - q.total()) + ")."
                            + " It turns into a Safe Zone that only you can build in. Giving it up later returns half.";
                    if (r.status == Status.PLUNDERER) body += " As a Drifter you also pay " + Economies.fmt(LandRules.plundererFee(server) * toBuy.size()) + " a day for it.";
                    if (bank < q.total()) land.add(Row.note("Your bank has " + Economies.fmt(bank) + ", so you can't afford this yet."));
                    else land.add(Row.button("Buy " + n + " · " + Economies.fmt(q.total()), Row.confirm("Buy " + n + "?", body, "Buy for " + Economies.fmt(q.total()), "land buy menu")));
                } else land.add(Row.note(q.error()));
            }
            if (!toGive.isEmpty()) {
                long refund = Plots.refundFor(server, dim.toString(), toGive);
                String n = toGive.size() + (toGive.size() == 1 ? " Chunk" : " Chunks");
                land.add(Row.row("minecraft:filled_map", "Give Up " + n, refund > 0 ? Economies.fmt(refund) + " back" : "Nothing back", WHITE));
                land.add(Row.button("Give Up " + n, Row.confirm("Give Up " + n + "?",
                        "They become Rogue Lands again, and anyone can claim them. " + (refund > 0 ? "You get " + Economies.fmt(refund) + " back, half of what you paid." : "You get nothing back for them."),
                        "Give It Up", "land sell menu")));
            }
            List<long[]> toGov = new ArrayList<>();
            for (long[] c : picked) {
                var cl = claims.get(dim, (int) c[0], (int) c[1]);
                if (cl != null && xaero.pac.common.server.player.config.PlayerConfig.SERVER_CLAIM_UUID.equals(cl.getPlayerId())) toGov.add(c);
            }
            boolean builds = false;
            for (String k : dev.neoplex.core.building.Buildings.KINDS) builds |= dev.neoplex.core.gov.Government.can(server, me, dev.neoplex.core.building.Buildings.perm(k));
            if (!toGov.isEmpty() && toGov.size() == picked.size() && builds) {
                String n = toGov.size() + (toGov.size() == 1 ? " Government Chunk" : " Government Chunks");
                for (String k : dev.neoplex.core.building.Buildings.KINDS) {
                    if (!dev.neoplex.core.gov.Government.can(server, me, dev.neoplex.core.building.Buildings.perm(k))) continue;
                    String pretty = dev.neoplex.core.building.Buildings.pretty(k);
                    land.add(Row.button("Make a " + pretty, Row.confirm("Make a " + pretty + "?", "These " + n.toLowerCase(java.util.Locale.ROOT) + " become a " + pretty + ". Storage placed inside links itself.", "Make It a " + pretty, "gov building new " + k)));
                }
                for (String id : dev.neoplex.core.building.Buildings.ids(server)) {
                    var bt = dev.neoplex.core.building.Buildings.get(server, id);
                    if (bt.getString("dim").equals(dim.toString()) && dev.neoplex.core.gov.Government.can(server, me, dev.neoplex.core.building.Buildings.perm(dev.neoplex.core.building.Buildings.kind(bt))))
                        land.add(Row.button("Add to " + dev.neoplex.core.building.Buildings.name(bt), "gov building " + id + " extend"));
                }
            } else if (toBuy.isEmpty() && toGive.isEmpty())
                land.add(Row.note(!toGov.isEmpty() && toGov.size() == picked.size() ? "That's government land." : "Those chunks belong to someone else."));
        } else {
            Plots.PICKED.remove(me);
            land.add(Row.section("Where You Stand"));
            var here = claims.get(dim, cp);
            UUID owner = here == null ? null : here.getPlayerId();
            if (owner != null) {
                String name = LandNames.name(server, here);
                boolean mine = owner.equals(me);
                land.add(Row.row("minecraft:filled_map", "Name", name, WHITE));
                land.add(Row.row("minecraft:player_head", "Owner", mine ? "You" : xaero.pac.common.server.player.config.PlayerConfig.SERVER_CLAIM_UUID.equals(owner) ? "The Government" : LandNames.ownerName(server, owner), mine ? GREEN : WHITE));
                if (mine) land.add(Row.input("Rename", name, "land name {}"));
            } else {
                land.add(Row.row("minecraft:filled_map", "Name", "Unclaimed · Rogue Lands", RED));
                LandRules.Verdict v = LandRules.check(server, me, level, cp.x, cp.z);
                if (v == LandRules.Verdict.OK || v == LandRules.Verdict.NEEDS_LAND_WARRANT)
                    land.add(Row.row(COIN, "Next Chunk Costs", Economies.fmt(LandRules.price(server, me, level, cp.x, cp.z)), CORAL));
                if (v == LandRules.Verdict.NEEDS_LAND_WARRANT) land.add(Row.note("Drifters need a land warrant from the government to buy land."));
            }
        }

        land.add(Row.note("Click the map to pick chunks with the brush. Pick your own land to give it up. Scroll to zoom and drag to look around. Hover anyone's land to see whose it is, and click a color square under the map to change your color."));
        return land;
    }

    private static String clean(String s) { return s.replace('\t', ' ').replace('\n', ' '); }

    /** How many chunks one land (an owner's named sub-claim) has in this dimension. */
    private static int chunks(xaero.pac.common.server.claims.api.IServerClaimsManagerAPI claims, UUID owner, net.minecraft.resources.ResourceLocation dim, int sub) {
        var info = claims.getPlayerInfo(owner);
        if (info == null) return 0;
        int[] n = {0};
        info.getStream().filter(e -> e.getKey().equals(dim)).forEach(e -> e.getValue().getStream().forEach(list -> {
            if (list.getClaimState().getSubConfigIndex() == sub) n[0] += (int) list.getStream().count();
        }));
        return n[0];
    }

    private LandMenu() {}
}

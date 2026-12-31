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
        if (page.equals("build")) return build(p);
        List<Row> land = new ArrayList<>();
        if (page.equals("outskirts")) return outskirts(p);
        if (AccessMenu.owns(page)) return AccessMenu.rows(p, page);
        if (LandsMenu.owns(page)) return LandsMenu.rows(p, page);
        if (page.equals(OfficeMenu.LAND)) { List<Row> gov = OfficeMenu.land(p, "Land", picks(p)); if (gov != null) return gov; }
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
                String claimed = o + "#" + c.getSubConfigIndex();
                Character ch = landChar.get(claimed);
                int part = ch != null ? 0 : dev.neoplex.core.land.Lands.index(server, o, c.getSubConfigIndex());
                String key = o + "#" + part;
                if (ch == null && (ch = landChar.get(key)) != null) landChar.put(claimed, ch); // one land under two numbers
                if (ch == null) {
                    ch = (char) (0x100 + landChar.size());
                    landChar.put(key, ch);
                    landChar.put(claimed, ch);
                    boolean gov = PlayerConfig.SERVER_CLAIM_UUID.equals(o);
                    boolean mate = !o.equals(me) && !gov && myParty != null && myParty.getMemberInfo(o) != null;
                    char kind = o.equals(me) ? 'm' : gov ? 'g' : mate ? 't' : 'o';
                    int rgb = gov ? dev.neoplex.core.land.MapColors.GOVERNMENT : o.equals(me) ? dev.neoplex.core.land.MapColors.rgb(server, o)
                            : mate ? dev.neoplex.core.land.MapColors.teamRgb(server, myParty.getId()) : dev.neoplex.core.land.MapColors.shownRgb(server, o);
                    String who = o.equals(me) ? "You" : gov ? "The Government" : LandNames.owner(server, o);
                    table.append('\n').append(ch).append('\t').append(kind).append('\t').append(Integer.toHexString(rgb)).append('\t')
                            .append(clean(LandNames.name(server, c))).append('\t').append(clean(who)).append('\t').append(chunks(server, claims, o, dim, part));
                }
                cells.append(ch);
            }
        }
        cells.append(table);
        cells.append(outskirtsLayer(p, level, claims, ox, oz));
        // legend: your colour | your team's colour (empty if none) | what games before 0.28 call it | 1 if you may change its colour | its name
        String legend = Integer.toHexString(dev.neoplex.core.land.MapColors.rgb(server, me)) + "|"
                + (myParty == null ? "" : Integer.toHexString(dev.neoplex.core.land.MapColors.teamRgb(server, myParty.getId()))) + "|"
                + "Team|" + (dev.neoplex.core.land.MapColors.canEditTeam(p) ? "1" : "0") + "|" + (myParty == null ? "" : dev.neoplex.core.land.Teams.name(myParty));
        land.add(Row.map(cells.toString(), legend));
        long bank = dev.neoplex.core.bank.BankService.balance(server, me);
        int mine = 0;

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
                    if (bank < 0 || bank < q.total()) land.add(Row.note(n + (toBuy.size() == 1 ? " Costs " : " Cost ") + Economies.fmt(q.total()) + ". Your bank has " + Economies.fmt(bank) + ", so you can't afford this yet."));
                    else land.add(Row.button("Buy " + n + " · " + Economies.fmt(q.total()), Row.confirm("Buy " + n + "?", body, "Buy for " + Economies.fmt(q.total()), "land buy menu")));
                } else land.add(Row.note(q.total() > 0 ? n + " Would Cost " + Economies.fmt(q.total()) + ". " + q.error() : q.error()));
            }
            mine = toGive.size();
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
                land.add(Row.button("Make a Building", MenuPayload.PAGE + "build"));
            } else if (toBuy.isEmpty() && toGive.isEmpty())
                land.add(Row.note(!toGov.isEmpty() && toGov.size() == picked.size() ? "That's government land." : "Those chunks belong to someone else."));
            if ((toBuy.size() == picked.size() || toGov.size() == picked.size()) && dev.neoplex.core.gov.Government.can(server, me, dev.neoplex.core.gov.Role.Perm.LAND_WARRANTS))
                land.add(Row.link(toGov.isEmpty() ? "minecraft:golden_helmet" : "minecraft:filled_map", toGov.isEmpty() ? "For the Government" : "Give Up", "", GREY, MenuPayload.PAGE + OfficeMenu.LAND));
        } else {
            Plots.PICKED.remove(me);
        }

        land.add(Row.button("Show Borders", MenuPayload.CLIENT_BORDERS)); // label and switch handled on the player's own game
        LandsMenu.links(land, p, owned, mine);
        AccessMenu.links(land, p, owned > 0);
        if (owned > 0 || dev.neoplex.core.land.Outskirts.speaksFor(p, true) != null)
            land.add(Row.link("minecraft:fern", "Outskirts", "Who Can Buy", GREY, MenuPayload.PAGE + "outskirts"));
        land.add(Row.note("Click to pick chunks, yours to give them up. Drag to move, scroll to zoom."));
        return land;
    }

    /**
     * The Outskirts on the map, as one more line after the lands: "~outskirts", then a character per chunk ('.' for none),
     * then each one's name and what it means. Older games skip a line with so few parts.
     */
    private static String outskirtsLayer(ServerPlayer p, net.minecraft.server.level.ServerLevel level, xaero.pac.common.server.claims.api.IServerClaimsManagerAPI claims, int ox, int oz) {
        var around = dev.neoplex.core.land.Outskirts.around(level, ox, oz, GRID);
        var dim = level.dimension().location();
        Map<java.util.Set<UUID>, Character> chars = new LinkedHashMap<>();
        StringBuilder cells = new StringBuilder(GRID * GRID), names = new StringBuilder();
        for (int z = 0; z < GRID; z++)
            for (int x = 0; x < GRID; x++) {
                var os = around[z][x];
                if (os == null || claims.get(dim, ox + x, oz + z) != null) { cells.append('.'); continue; }
                Character ch = chars.get(os);
                if (ch == null) {
                    ch = (char) (0x100 + chars.size());
                    chars.put(os, ch);
                    boolean build = false;
                    for (UUID o : os) build |= dev.neoplex.core.land.Outskirts.belongs(p, o);
                    String title = dev.neoplex.core.land.Outskirts.title(p, os);
                    String note = dev.neoplex.core.land.Outskirts.canBuy(p, os) ? "You Can Buy Here" : build ? "You Can Build Here, but Ask Before You Buy" : "Ask Them Before You Buy";
                    names.append('\u001F').append(clean(title)).append('|').append(note);
                }
                cells.append(ch);
            }
        return chars.isEmpty() ? "" : "\n~outskirts\t" + cells + "\t" + names.substring(1);
    }

    /** The Outskirts page: what they are, and who may buy land in yours (and the government's, for its officials). */
    static List<Row> outskirts(ServerPlayer p) {
        var server = p.getServer();
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Land", ""));
        rows.add(Row.section("Outskirts"));
        int os = dev.neoplex.core.Config.OUTSKIRTS_SETTLER.get(), og = dev.neoplex.core.Config.OUTSKIRTS_GOVERNMENT.get();
        rows.add(Row.note("The first " + (os == 1 ? "chunk" : os + " chunks") + " around a Settler's land, and " + og + " around the government's. Only the owner and their team can build or buy there. PvP is on, and chests aren't locked."));
        boolean mine = p.getUUID() != null && dev.neoplex.core.data.PPData.get(server).player(p.getUUID()).status == dev.neoplex.core.data.Status.PROTECTED;
        if (mine) {
            rows.add(Row.section("Who Can Buy in Yours"));
            list(rows, server, dev.neoplex.core.land.Outskirts.allowedList(server, p.getUUID()), "land outskirts deny ");
            rows.add(Row.input("Player Name", "", "Let Them Buy", "land outskirts allow {}"));
        } else rows.add(Row.note("Drifter land has no Outskirts."));
        if (dev.neoplex.core.land.Outskirts.speaksFor(p, true) != null) {
            rows.add(Row.section("Who Can Buy Near Government Land"));
            list(rows, server, dev.neoplex.core.land.Outskirts.allowedList(server, dev.neoplex.core.land.Outskirts.GOVERNMENT), "land outskirts government deny ");
            rows.add(Row.input("Player Name", "", "Let Them Buy", "land outskirts government allow {}"));
        }
        return rows;
    }

    private static void list(List<Row> rows, net.minecraft.server.MinecraftServer server, List<UUID> ids, String deny) {
        if (ids.isEmpty()) { rows.add(Row.note("Nobody yet.")); return; }
        for (UUID id : ids) {
            boolean gov = dev.neoplex.core.land.Outskirts.GOVERNMENT.equals(id);
            String name = gov ? "The Government" : dev.neoplex.core.land.LandNames.ownerName(server, id);
            rows.add(Row.row(gov ? "minecraft:bell" : "minecraft:player_head", name, "", WHITE));
            rows.add(Row.button("Remove " + name, deny + (gov ? "government" : name)));
        }
    }

    /** What the picked government chunks can become: a new building, or part of one that's there. */
    private static List<Row> build(ServerPlayer p) {
        var server = p.getServer();
        List<Row> rows = GovMenu.newBuilding(p);
        rows.set(0, Row.back("Land", picks(p)));
        boolean first = true;
        for (String id : dev.neoplex.core.building.Buildings.ids(server)) {
            var b = dev.neoplex.core.building.Buildings.get(server, id);
            String kind = dev.neoplex.core.building.Buildings.kind(b);
            if (!b.getString("dim").equals(p.serverLevel().dimension().location().toString()) || !dev.neoplex.core.gov.Government.can(server, p.getUUID(), dev.neoplex.core.building.Buildings.perm(kind))) continue;
            if (first) rows.add(Row.section("Or Add to One"));
            first = false;
            rows.add(Row.link(GovMenu.icon(kind), dev.neoplex.core.building.Buildings.name(b), "", GREY, "gov building " + id + " extend"));
        }
        return rows;
    }

    /** The map with the same chunks still picked. */
    static String picks(ServerPlayer p) {
        StringBuilder back = new StringBuilder();
        for (long[] c : Plots.PICKED.getOrDefault(p.getUUID(), List.of())) back.append(back.isEmpty() ? "s=" : ",").append(c[0]).append(',').append(c[1]);
        return back.toString();
    }

    private static String clean(String s) { return s.replace('\t', ' ').replace('\n', ' '); }

    /** How many chunks one land (an owner's named sub-claim) has in this dimension. */
    private static int chunks(net.minecraft.server.MinecraftServer server, xaero.pac.common.server.claims.api.IServerClaimsManagerAPI claims, UUID owner, net.minecraft.resources.ResourceLocation dim, int sub) {
        var info = claims.getPlayerInfo(owner);
        if (info == null) return 0;
        int[] n = {0};
        info.getStream().filter(e -> e.getKey().equals(dim)).forEach(e -> e.getValue().getStream().forEach(list -> {
            if (dev.neoplex.core.land.Lands.index(server, owner, list.getClaimState().getSubConfigIndex()) == sub) n[0] += (int) list.getStream().count();
        }));
        return n[0];
    }

    private LandMenu() {}
}

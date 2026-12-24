package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.rules.LandMath;
import dev.neoplex.core.land.LandNames;
import dev.neoplex.core.land.LandRules;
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
    static final int MAP_W = 13, MAP_H = 7;

    static List<Row> rows(ServerPlayer p, PlayerRecord r, String page) {
        var server = p.getServer();
        var level = p.serverLevel();
        var eco = Economies.get();
        UUID me = p.getUUID();
        List<Row> land = new ArrayList<>();
        int plots = Opac.ownedChunks(server, me);
        land.add(Row.heading("Land", plots + (plots == 1 ? " Plot" : " Plots"), WHITE));

        // The map: one letter per chunk. m yours, g government, o someone else's, r unclaimed (Rogue Lands).
        ChunkPos cp = p.chunkPosition();
        var claims = Opac.api(server).getServerClaimsManager();
        var dim = level.dimension().location();
        StringBuilder cells = new StringBuilder();
        for (int dz = -MAP_H / 2; dz <= MAP_H / 2; dz++) {
            if (cells.length() > 0) cells.append('/');
            for (int dx = -MAP_W / 2; dx <= MAP_W / 2; dx++) {
                var c = claims.get(dim, cp.x + dx, cp.z + dz);
                UUID o = c == null ? null : c.getPlayerId();
                cells.append(o == null ? 'r' : o.equals(me) ? 'm' : PlayerConfig.SERVER_CLAIM_UUID.equals(o) ? 'g' : 'o');
            }
        }
        land.add(Row.map(cells.toString(), "Your Land|Government|Someone Else's|Rogue Lands (Unclaimed)"));

        land.add(Row.section("This Plot"));
        var here = claims.get(dim, cp);
        UUID owner = here == null ? null : here.getPlayerId();
        long bank = eco.bank(me);
        if (owner != null) {
            String name = LandNames.name(server, here);
            boolean mine = owner.equals(me);
            land.add(Row.row("minecraft:filled_map", "Name", name, WHITE));
            land.add(Row.row("minecraft:player_head", "Owner", mine ? "You" : LandNames.ownerName(server, owner), mine ? GREEN : WHITE));
            if (mine) {
                Long paid = PPData.get(server).landPaid.get(PPData.chunkKey(dim.toString(), cp.x, cp.z));
                long refund = paid == null ? 0 : LandMath.refund(paid, Config.LAND_DONATION_REFUND.get());
                land.add(Row.input("Rename This Plot", name, "land name {}"));
                land.add(Row.button("Give Up This Plot", Row.confirm("Give Up This Plot?",
                        "\"" + name + "\" becomes Rogue Lands again, and anyone can claim it. "
                                + (refund > 0 ? "You get " + Economies.fmt(refund) + " back, half of what you paid." : "You get nothing back for it."),
                        "Give It Up", "oclaims unclaim")));
            }
        } else {
            LandRules.Verdict v = LandRules.check(server, me, level, cp.x, cp.z);
            long price = LandRules.price(server, me, level, cp.x, cp.z);
            land.add(Row.row("minecraft:filled_map", "Name", "Unclaimed · Rogue Lands", RED));
            if (v == LandRules.Verdict.OK) {
                land.add(Row.row(COIN, "Price for You", Economies.fmt(price), CORAL));
                String body = "You pay " + Economies.fmt(price) + " from your bank (" + Economies.fmt(bank) + " → " + Economies.fmt(bank - price) + ")."
                        + (bank < price ? " You're short, so the rest becomes debt." : "")
                        + " It turns into a Safe Zone that only you can build in. Giving it up later returns half.";
                if (r.status == Status.PLUNDERER) body += " As a Drifter you also pay " + Economies.fmt(LandRules.plundererFee(server)) + " a day for it.";
                land.add(Row.button("Buy This Plot · " + Economies.fmt(price), Row.confirm("Buy This Plot?", body, "Buy for " + Economies.fmt(price), "oclaims claim")));
            } else if (v == LandRules.Verdict.NEEDS_LAND_WARRANT) {
                land.add(Row.row(COIN, "Price with a Warrant", Economies.fmt(price), WHITE));
                land.add(Row.note("Drifters need a land warrant from the government to buy land."));
            } else land.add(Row.note(Config.REFUSAL_MESSAGE.get()));
        }

        // Your plots, grouped by name.
        if (plots > 0 && claims.hasPlayerInfo(me)) {
            land.add(Row.section("Your Plots"));
            Map<String, int[]> byName = new LinkedHashMap<>(); // name -> count, x, z of the first chunk
            claims.getPlayerInfo(me).getStream().forEach(e -> e.getValue().getStream().forEach(list -> {
                String n = LandNames.name(server, list.getClaimState());
                list.getStream().forEach(pos -> {
                    int[] v = byName.computeIfAbsent(n, k -> new int[] {0, pos.getMiddleBlockX(), pos.getMiddleBlockZ()});
                    v[0]++;
                });
            }));
            int shown = 0;
            for (var e : byName.entrySet()) {
                if (shown++ >= 20) break;
                int[] v = e.getValue();
                land.add(Row.row("minecraft:oak_sign", e.getKey(), v[0] + (v[0] == 1 ? " plot" : " plots") + " · " + v[1] + ", " + v[2], WHITE));
            }
        }
        land.add(Row.note("Stand in a chunk to buy it. Each plot you own makes the next one cost a little more."));
        return land;
    }

    private LandMenu() {}
}

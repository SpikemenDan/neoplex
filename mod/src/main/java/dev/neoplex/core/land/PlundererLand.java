package dev.neoplex.core.land;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.PriceHistory;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Land owned by Plunderers stays a safe zone but pays a daily fee per chunk. A Protected player who becomes a
 * Plunderer keeps their land and starts paying. Unpaid fees take the bank below zero; while it is further down than
 * landRepossessDebt, the government takes back one chunk per day with no refund.
 */
public final class PlundererLand {
    /** Once a minute: bills when the day changes. */
    public static void tick(MinecraftServer server) {
        PPData d = PPData.get(server);
        long today = PriceHistory.dayNow();
        if (d.lastLandFeeDay == today) return;
        boolean first = d.lastLandFeeDay < 0;
        d.lastLandFeeDay = today;
        d.setDirty();
        if (!first) bill(server);
    }

    public static long bill(MinecraftServer server) {
        PPData d = PPData.get(server);
        long fee = LandRules.plundererFee(server);
        long total = 0;
        for (Map.Entry<UUID, PlayerRecord> e : new ArrayList<>(d.players.entrySet())) {
            if (e.getValue().status != Status.PLUNDERER) continue;
            UUID id = e.getKey();
            int chunks = Opac.ownedChunks(server, id);
            if (chunks <= 0) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            long owed = fee * chunks;
            var ch = Payments.chargeWithDebt(server, id, p, owed, Treasury.LAND, dev.neoplex.core.economy.Statement.Kind.LAND_FEE, 0, "");
            total += owed;
            String msg = "Drifter land fee for " + chunks + " chunk(s): " + Economies.fmt(owed)
                    + (ch.toDebt() > 0 ? ". Your bank is at " + Economies.fmt(dev.neoplex.core.bank.BankService.balance(server, id)) + " now." : ".");
            if (Config.PLUNDERER_LAND_REPOSSESS.get() && d.player(id).debt > Config.LAND_REPOSSESS_DEBT.get()) {
                String taken = repossessOne(server, id);
                if (taken != null) msg += " That's over the limit of " + Economies.fmt(Config.LAND_REPOSSESS_DEBT.get()) + " below zero, so the government took back chunk " + taken + ".";
            }
            if (p != null) p.sendSystemMessage(dev.neoplex.core.Theme.msg(msg));
        }
        d.setDirty();
        if (total > 0) Warehouse.log(server, "[land] Drifter land fees billed " + total);
        return total;
    }

    /** Unclaims one of the player's chunks (no refund). Returns "x, z" or null. */
    static String repossessOne(MinecraftServer server, UUID id) {
        var mgr = Opac.api(server).getServerClaimsManager();
        if (!mgr.hasPlayerInfo(id)) return null;
        List<Object[]> all = new ArrayList<>();
        mgr.getPlayerInfo(id).getStream().forEach(dim -> dim.getValue().getStream()
                .forEach(list -> list.getStream().forEach(pos -> all.add(new Object[]{dim.getKey(), pos}))));
        if (all.isEmpty()) return null;
        Object[] last = all.get(all.size() - 1);
        ResourceLocation dim = (ResourceLocation) last[0];
        ChunkPos pos = (ChunkPos) last[1];
        mgr.unclaim(dim, pos.x, pos.z);
        Outskirts.forget();
        PPData d = PPData.get(server);
        d.landPaid.remove(PPData.chunkKey(dim.toString(), pos.x, pos.z));
        d.setDirty();
        Warehouse.log(server, "[land] repossessed " + dim + " " + pos.x + "," + pos.z + " from " + id + " for unpaid debt");
        return pos.x + ", " + pos.z;
    }

    /** Tells a player who just became a Plunderer that their land now pays the daily fee. */
    public static void onStatusChanged(MinecraftServer server, UUID id, Status s) {
        if (s != Status.PLUNDERER) return;
        int chunks = Opac.ownedChunks(server, id);
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (chunks <= 0 || p == null) return;
        p.sendSystemMessage(dev.neoplex.core.Theme.msg("Your " + chunks + " chunk(s) stay safe, but Drifter land costs "
                + Economies.fmt(LandRules.plundererFee(server)) + " a day per chunk ("
                + Economies.fmt(LandRules.plundererFee(server) * chunks) + " a day for you)."));
    }

    private PlundererLand() {}
}

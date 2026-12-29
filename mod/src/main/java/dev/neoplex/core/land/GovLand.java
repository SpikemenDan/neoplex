package dev.neoplex.core.land;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.PriceHistory;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.LandMath;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.server.player.config.PlayerConfig;

/**
 * The government buys its land with treasury money (user 2026-12-24). The money disappears, as it does for players.
 * Land the admin claims for the government before opening day stays free; it refunds nothing when given up.
 */
public final class GovLand {
    private GovLand() {}

    private static CompoundTag bought(PPData d) { return d.extra.getCompound("govLand"); }

    /** Chunks counted for the price rise: the bought ones, plus the free ones when govLandCountFree is on. */
    private static int counted(MinecraftServer server) {
        int n = bought(PPData.get(server)).size();
        if (Config.GOV_LAND_COUNT_FREE.get()) n = Math.max(n, Opac.ownedChunks(server, PlayerConfig.SERVER_CLAIM_UUID));
        return n;
    }

    public static long price(MinecraftServer server, ServerLevel level, int cx, int cz) {
        return LandMath.price(Config.GOV_LAND_PRICE.get(), Config.GOV_LAND_PERCENT.get(), counted(server),
                LandRules.hasUnopenedLoot(level, cx, cz), Config.LAND_LOOT_MULTIPLIER.get(),
                LandRules.needsWarrant(level.dimension().location().toString()) ? Config.WARRANT_PRICE_PER_CHUNK.get() : 0, // it issues warrants, but pays the same extra
                Config.LAND_COMPOUND.get());
    }

    /** Today's land spending limit, or -1 when there is none. */
    private static long dailyLimit(MinecraftServer server) {
        long per = Config.GOV_LAND_DAILY_PER_PLAYER.get();
        if (per <= 0) return -1;
        int active = Math.max(Config.GOV_LAND_DAILY_MIN_PLAYERS.get(), dev.neoplex.core.market.EconomyDaily.activePlayers(server));
        return per * active;
    }

    private static long spentToday(PPData d) {
        CompoundTag t = d.extra.getCompound("govLandSpent");
        return t.getLong("day") == PriceHistory.dayNow() ? t.getLong("spent") : 0;
    }

    public static Component buy(ServerPlayer official) {
        MinecraftServer server = official.getServer();
        ServerLevel level = official.serverLevel();
        int cx = official.chunkPosition().x, cz = official.chunkPosition().z;
        if (Opac.owner(level, official.blockPosition()) != null) return Component.literal("This chunk is already claimed.");
        if (LandRules.isDecoy(level, cx, cz) || LandRules.nearForbiddenStructure(level, cx, cz)) return Component.literal(Config.REFUSAL_MESSAGE.get());
        var near = Outskirts.owners(level, cx, cz);
        if (!near.isEmpty() && !near.contains(Outskirts.GOVERNMENT) && near.stream().noneMatch(o -> Outskirts.allowed(server, o, official.getUUID()) || Outskirts.allowed(server, o, Outskirts.GOVERNMENT)))
            return Component.literal("That's in the Outskirts of " + Outskirts.names(server, near) + ". Ask them to let the government buy there.");
        long price = price(server, level, cx, cz);
        PPData d = PPData.get(server);
        if (Treasury.balance(server) < price)
            return Component.literal("The treasury can't pay for this chunk: it costs " + Economies.fmt(price) + " and holds " + Economies.fmt(Treasury.balance(server)) + ".");
        long limit = dailyLimit(server);
        if (limit >= 0 && spentToday(d) + price > limit)
            return Component.literal("The government has spent " + Economies.fmt(spentToday(d)) + " of today's " + Economies.fmt(limit) + " for land.");
        var claim = Opac.api(server).getServerClaimsManager().claim(level.dimension().location(), PlayerConfig.SERVER_CLAIM_UUID, 0, cx, cz, false);
        if (claim == null || !PlayerConfig.SERVER_CLAIM_UUID.equals(claim.getPlayerId())) return Component.literal("The chunk couldn't be claimed.");
        Treasury.spend(server, Treasury.LAND, price);
        String key = PPData.chunkKey(level.dimension().location().toString(), cx, cz);
        CompoundTag t = bought(d); t.putLong(key, price); d.extra.put("govLand", t);
        CompoundTag s = d.extra.getCompound("govLandSpent");
        if (s.getLong("day") != PriceHistory.dayNow()) { s = new CompoundTag(); s.putLong("day", PriceHistory.dayNow()); }
        s.putLong("spent", s.getLong("spent") + price); d.extra.put("govLandSpent", s);
        d.setDirty();
        String who = official.getGameProfile().getName();
        String line = who + " bought chunk " + cx + ", " + cz + " (" + level.dimension().location().getPath() + ") for the government for "
                + Economies.fmt(price) + ". Treasury left: " + Economies.fmt(Treasury.balance(server)) + ".";
        server.getPlayerList().broadcastSystemMessage(dev.neoplex.core.Theme.msg("[Government] " + line), false);
        Warehouse.log(server, "[gov land] " + line);
        return Component.literal("Bought.");
    }

    /** Whether a government vault, counter, bank, dock or trade port sits in this chunk or one next to it (big vaults cross borders). */
    static boolean holdsGovernmentStorage(MinecraftServer server, ServerLevel level, int cx, int cz) {
        PPData d = PPData.get(server);
        java.util.List<String> keys = new java.util.ArrayList<>(d.vaults);
        for (PPData.Counter c : d.counters.values()) { keys.add(c.pos); keys.add(c.intake); keys.add(c.shelf); }
        CompoundTag ship = d.extra.getCompound("shipping");
        keys.addAll(ship.getCompound("docks").getAllKeys());
        CompoundTag ports = ship.getCompound("ports");
        for (String n : ports.getAllKeys()) keys.add(ports.getCompound(n).getString("pos"));
        String dim = level.dimension().location() + "|";
        for (String k : keys) {
            if (k == null || !k.startsWith(dim)) continue;
            var pos = Warehouse.pos(k);
            if (Math.abs((pos.getX() >> 4) - cx) <= 1 && Math.abs((pos.getZ() >> 4) - cz) <= 1) return true;
        }
        return false;
    }

    public static Component sell(ServerPlayer official) {
        MinecraftServer server = official.getServer();
        ServerLevel level = official.serverLevel();
        int cx = official.chunkPosition().x, cz = official.chunkPosition().z;
        if (!Opac.isGovernmentLand(level, official.blockPosition())) return Component.literal("This chunk isn't government land.");
        PPData d = PPData.get(server);
        String key = PPData.chunkKey(level.dimension().location().toString(), cx, cz);
        CompoundTag t = bought(d);
        if (!t.contains(key) && !official.hasPermissions(2)) return Component.literal("Only an admin can give up land the government was given.");
        if (holdsGovernmentStorage(server, level, cx, cz))
            return Component.literal("A government vault, counter, bank, dock or trade port is in this chunk or next to it. Remove it before giving the land up.");
        long paid = t.contains(key) ? t.getLong(key) : 0; // land the admin set up for free refunds nothing
        Opac.api(server).getServerClaimsManager().unclaim(level.dimension().location(), cx, cz);
        if (Opac.owner(level, official.blockPosition()) != null) return Component.literal("The chunk couldn't be given up.");
        t.remove(key); d.extra.put("govLand", t);
        long refund = LandMath.refund(paid, Config.LAND_DONATION_REFUND.get());
        Treasury.refundToGovernment(server, refund);
        d.setDirty();
        String line = official.getGameProfile().getName() + " gave up government chunk " + cx + ", " + cz + ". Refund to the treasury: "
                + Economies.fmt(refund) + ".";
        server.getPlayerList().broadcastSystemMessage(dev.neoplex.core.Theme.msg("[Government] " + line), false);
        Warehouse.log(server, "[gov land] " + line);
        return Component.literal("Given up.");
    }

    public static Component quote(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int cx = p.chunkPosition().x, cz = p.chunkPosition().z;
        if (Opac.owner(level, p.blockPosition()) != null) return Component.literal("This chunk is already claimed.");
        if (LandRules.isDecoy(level, cx, cz) || LandRules.nearForbiddenStructure(level, cx, cz)) return Component.literal(Config.REFUSAL_MESSAGE.get());
        return Component.literal("This chunk costs the government " + Economies.fmt(price(p.getServer(), level, cx, cz)) + ". Treasury: "
                + Economies.fmt(Treasury.balance(p.getServer())) + ".");
    }
}

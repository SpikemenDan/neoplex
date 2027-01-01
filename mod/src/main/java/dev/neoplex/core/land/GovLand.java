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
import net.minecraft.world.level.ChunkPos;
import xaero.pac.common.server.player.config.PlayerConfig;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    private static long price(MinecraftServer server, ServerLevel level, int cx, int cz, int owned) {
        return LandMath.price(Config.GOV_LAND_PRICE.get(), Config.GOV_LAND_PERCENT.get(), owned,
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

    /** Chunks a command is about: "" is the one you stand in, "menu" what you picked on the Land map, else "x,z x,z ...". */
    private static List<long[]> chunks(ServerPlayer p, String arg) {
        List<long[]> cs = arg.isEmpty() ? List.of(new long[] {p.chunkPosition().x, p.chunkPosition().z})
                : arg.trim().equals("menu") ? Plots.PICKED.getOrDefault(p.getUUID(), List.of()) : Plots.parse(arg);
        if (arg.trim().equals("menu")) Plots.PICKED.remove(p.getUUID());
        Map<Long, long[]> once = new LinkedHashMap<>();
        for (long[] c : cs) once.putIfAbsent(ChunkPos.asLong((int) c[0], (int) c[1]), c);
        return new ArrayList<>(once.values());
    }

    /** What these chunks cost the government in turn, their total, and why they can't be bought (or null). */
    public record Quote(List<Long> prices, long total, String error) {}

    public static Quote quote(ServerPlayer official, List<long[]> cs) {
        MinecraftServer server = official.getServer();
        ServerLevel level = official.serverLevel();
        String far = away(official, cs);
        if (far != null) return new Quote(List.of(), 0, far);
        for (long[] c : cs) {
            int cx = (int) c[0], cz = (int) c[1];
            if (Opac.api(server).getServerClaimsManager().get(level.dimension().location(), cx, cz) != null)
                return new Quote(List.of(), 0, cs.size() == 1 ? "This chunk is already claimed." : "Some of those chunks are already claimed.");
            if (LandRules.isDecoy(level, cx, cz) || LandRules.nearForbiddenStructure(level, cx, cz)) return new Quote(List.of(), 0, Config.REFUSAL_MESSAGE.get());
            String ask = Outskirts.mayGovernmentBuy(server, level, cx, cz);
            if (ask != null) return new Quote(List.of(), 0, ask);
        }
        List<Long> prices = new ArrayList<>();
        long total = 0;
        int owned = counted(server);
        for (long[] c : cs) { long n = price(server, level, (int) c[0], (int) c[1], owned++); prices.add(n); total += n; }
        long limit = dailyLimit(server), spent = spentToday(PPData.get(server));
        String error = null;
        if (Treasury.balance(server) < total)
            error = "The treasury can't pay for " + (cs.size() == 1 ? "this chunk: it costs " : "these chunks: they cost ") + Economies.fmt(total) + ", and it has " + Economies.fmt(Treasury.balance(server)) + ".";
        else if (limit >= 0 && spent + total > limit) error = "The government has spent " + Economies.fmt(spent) + " of today's " + Economies.fmt(limit) + " for land.";
        return new Quote(prices, total, error);
    }

    /** The same limits as a player's purchase: not too many at once, and close to where the official stands (always so for one chunk they stand in). */
    private static String away(ServerPlayer p, List<long[]> cs) {
        if (cs.isEmpty()) return "Pick at least one chunk.";
        if (cs.size() > Config.PLOTS_PER_PURCHASE.get()) return "That's more than " + Config.PLOTS_PER_PURCHASE.get() + " chunks at once.";
        int reach = Config.PLOTS_MAX_AWAY.get();
        for (long[] c : cs)
            if (Math.max(Math.abs(c[0] - p.chunkPosition().x), Math.abs(c[1] - p.chunkPosition().z)) > reach) return "The chunks have to be within " + reach + " chunks of where you're standing.";
        return null;
    }

    /** Buys them all or none, and only if the total isn't more than {@code most}, which is what the official agreed to. */
    public static Component buy(ServerPlayer official, String arg, long most) {
        MinecraftServer server = official.getServer();
        ServerLevel level = official.serverLevel();
        List<long[]> cs = chunks(official, arg);
        Quote q = quote(official, cs);
        if (q.error != null) return Component.literal(q.error);
        if (q.total > most) return Component.literal("It costs " + Economies.fmt(q.total) + " now. Nothing was bought.");
        PPData d = PPData.get(server);
        var dim = level.dimension().location();
        CompoundTag t = bought(d);
        long price = 0;
        int n = 0;
        for (int i = 0; i < cs.size(); i++) {
            int cx = (int) cs.get(i)[0], cz = (int) cs.get(i)[1];
            var claim = Opac.api(server).getServerClaimsManager().claim(dim, PlayerConfig.SERVER_CLAIM_UUID, 0, cx, cz, false);
            if (claim == null || !PlayerConfig.SERVER_CLAIM_UUID.equals(claim.getPlayerId())) continue;
            t.putLong(PPData.chunkKey(dim.toString(), cx, cz), q.prices.get(i));
            price += q.prices.get(i);
            n++;
        }
        Outskirts.forget(); // claims made straight through the API skip the claim listener
        if (n == 0) return Component.literal(cs.size() == 1 ? "The chunk couldn't be claimed." : "The chunks couldn't be claimed.");
        Treasury.spend(server, Treasury.LAND, price);
        d.extra.put("govLand", t);
        CompoundTag s = d.extra.getCompound("govLandSpent");
        if (s.getLong("day") != PriceHistory.dayNow()) { s = new CompoundTag(); s.putLong("day", PriceHistory.dayNow()); }
        s.putLong("spent", s.getLong("spent") + price); d.extra.put("govLandSpent", s);
        d.setDirty();
        tell(server, official.getGameProfile().getName() + " bought " + named(n, cs) + " (" + dim.getPath() + ") for the government for "
                + Economies.fmt(price) + ". Treasury left: " + Economies.fmt(Treasury.balance(server)) + ".");
        return Component.literal("Bought.");
    }

    private static String named(int n, List<long[]> cs) { return n == 1 ? "chunk " + cs.get(0)[0] + ", " + cs.get(0)[1] : n + " chunks around " + cs.get(0)[0] + ", " + cs.get(0)[1]; }

    private static void tell(MinecraftServer server, String line) {
        server.getPlayerList().broadcastSystemMessage(dev.neoplex.core.Theme.msg("[Government] " + line), false);
        Warehouse.log(server, "[gov land] " + line);
    }

    /** Whether a government vault, counter, bank, dock or trade port sits in this chunk or one next to it (big vaults cross borders). */
    static boolean holdsGovernmentStorage(MinecraftServer server, ServerLevel level, int cx, int cz) {
        PPData d = PPData.get(server);
        java.util.List<String> keys = new java.util.ArrayList<>(d.vaults);
        for (PPData.Counter c : d.counters.values()) { keys.add(c.pos); keys.addAll(Warehouse.split(c.intake)); keys.addAll(Warehouse.split(c.shelf)); }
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
        String dimExact = level.dimension().location().toString();
        long chunkLong = ChunkPos.asLong(cx, cz);
        for (String bid : dev.neoplex.core.building.Buildings.ids(server)) {
            CompoundTag b = dev.neoplex.core.building.Buildings.get(server, bid);
            if (b == null || !dimExact.equals(b.getString("dim"))) continue;
            int[] bx = dev.neoplex.core.building.Buildings.box(b);
            if (bx != null ? dev.neoplex.core.building.BuildingBox.overlapsChunk(bx, cx, cz) : dev.neoplex.core.building.Buildings.chunks(b).contains(chunkLong))
                return true;
        }
        return false;
    }

    /** Why the official can't give these chunks up, or null. */
    public static String keeps(ServerPlayer official, List<long[]> cs) {
        MinecraftServer server = official.getServer();
        ServerLevel level = official.serverLevel();
        String far = away(official, cs);
        if (far != null) return far;
        CompoundTag t = bought(PPData.get(server));
        for (long[] c : cs) {
            int cx = (int) c[0], cz = (int) c[1];
            var claim = Opac.api(server).getServerClaimsManager().get(level.dimension().location(), cx, cz);
            if (claim == null || !PlayerConfig.SERVER_CLAIM_UUID.equals(claim.getPlayerId())) return cs.size() == 1 ? "This chunk isn't government land." : "Some of those chunks aren't government land.";
            if (!t.contains(PPData.chunkKey(level.dimension().location().toString(), cx, cz)) && !official.hasPermissions(2)) return "Only an admin can give up land the government was given.";
            if (holdsGovernmentStorage(server, level, cx, cz))
                return "A government vault, counter, bank, dock or trade port is in " + (cs.size() == 1 ? "this chunk" : "one of these chunks") + " or next to it. Remove it before giving the land up.";
        }
        return null;
    }

    /** What the treasury gets back for them. Land the admin set up for free refunds nothing. */
    public static long refund(ServerPlayer p, List<long[]> cs) {
        CompoundTag t = bought(PPData.get(p.server));
        long paid = 0;
        for (long[] c : cs) paid += t.getLong(PPData.chunkKey(p.serverLevel().dimension().location().toString(), (int) c[0], (int) c[1]));
        return LandMath.refund(paid, Config.LAND_DONATION_REFUND.get());
    }

    public static Component sell(ServerPlayer official, String arg) {
        MinecraftServer server = official.getServer();
        List<long[]> cs = chunks(official, arg);
        String why = keeps(official, cs);
        if (why != null) return Component.literal(why);
        PPData d = PPData.get(server);
        var dim = official.serverLevel().dimension().location();
        var claims = Opac.api(server).getServerClaimsManager();
        List<long[]> gone = new ArrayList<>();
        for (long[] c : cs) {
            claims.unclaim(dim, (int) c[0], (int) c[1]);
            if (claims.get(dim, (int) c[0], (int) c[1]) == null) gone.add(c);
        }
        Outskirts.forget();
        if (gone.isEmpty()) return Component.literal(cs.size() == 1 ? "The chunk couldn't be given up." : "The chunks couldn't be given up.");
        long refund = refund(official, gone);
        CompoundTag t = bought(d);
        for (long[] c : gone) t.remove(PPData.chunkKey(dim.toString(), (int) c[0], (int) c[1]));
        d.extra.put("govLand", t);
        Treasury.refundToGovernment(server, refund);
        d.setDirty();
        tell(server, official.getGameProfile().getName() + " gave up government " + named(gone.size(), gone) + ". Refund to the treasury: " + Economies.fmt(refund) + ".");
        return Component.literal("Given up.");
    }

    public static Component quote(ServerPlayer p) {
        Quote q = quote(p, chunks(p, ""));
        if (q.total == 0 && q.error != null) return Component.literal(q.error);
        return Component.literal("This chunk costs the government " + Economies.fmt(q.total) + ". Treasury: " + Economies.fmt(Treasury.balance(p.getServer())) + ".");
    }
}

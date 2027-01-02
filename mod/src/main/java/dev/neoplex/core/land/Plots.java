package dev.neoplex.core.land;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.LandMath;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import xaero.pac.common.server.player.config.PlayerConfig;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Buying several chunks at once, as painted on the Land map with a brush. Each chunk is priced in turn, as if bought one
 * after another, and everything is checked before anything is claimed. Government land is separate (GovLand).
 */
public final class Plots {
    /** Set while this class claims or unclaims, so the claim listener lets those chunks through. */
    static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);
    /** What each player last picked on the Land map, so a confirm button can act on it without a long command. */
    public static final Map<UUID, List<long[]>> PICKED = new java.util.concurrent.ConcurrentHashMap<>();

    public static int size() { return 1; }
    public static int cell(int chunk) { return Math.floorDiv(chunk, size()); }

    public static List<ChunkPos> chunks(int px, int pz) {
        int s = size();
        List<ChunkPos> out = new ArrayList<>(s * s);
        for (int dz = 0; dz < s; dz++) for (int dx = 0; dx < s; dx++) out.add(new ChunkPos(px * s + dx, pz * s + dz));
        return out;
    }

    /** The plots (by grid cell) where the player owns at least one chunk, per dimension. */
    public static Map<String, Set<Long>> ownedCells(MinecraftServer server, UUID player) {
        Map<String, Set<Long>> out = new HashMap<>();
        var mgr = Opac.api(server).getServerClaimsManager();
        if (!mgr.hasPlayerInfo(player)) return out;
        mgr.getPlayerInfo(player).getStream().forEach(dim -> dim.getValue().getStream().forEach(list -> list.getStream()
                .forEach(pos -> out.computeIfAbsent(dim.getKey().toString(), k -> new HashSet<>()).add(ChunkPos.asLong(cell(pos.x), cell(pos.z))))));
        return out;
    }

    public static int owned(MinecraftServer server, UUID player) {
        int n = 0;
        for (Set<Long> s : ownedCells(server, player).values()) n += s.size();
        return n;
    }

    /** Why this plot can't be bought, or null. Every hidden-land refusal uses the same message. */
    public static String blocked(MinecraftServer server, UUID player, ServerLevel level, int px, int pz) {
        var mgr = Opac.api(server).getServerClaimsManager();
        ResourceLocation dim = level.dimension().location();
        for (ChunkPos c : chunks(px, pz)) {
            var claim = mgr.get(dim, c.x, c.z);
            if (claim != null) {
                UUID o = claim.getPlayerId();
                if (PlayerConfig.SERVER_CLAIM_UUID.equals(o)) return "Part of that is government land.";
                if (o.equals(player)) return "You already own some of those chunks.";
                return "Some of those chunks already belong to someone.";
            }
            if (LandRules.isDecoy(level, c.x, c.z) || LandRules.nearForbiddenStructure(level, c.x, c.z)) return Config.REFUSAL_MESSAGE.get();
        }
        return null;
    }

    static boolean unlooted(ServerLevel level, int px, int pz) {
        for (ChunkPos c : chunks(px, pz)) if (LandRules.hasUnopenedLoot(level, c.x, c.z)) return true;
        return false;
    }

    /** Price of one plot when the buyer already owns `owned` plots. */
    public static long price(MinecraftServer server, UUID player, ServerLevel level, int px, int pz, int owned) {
        String dim = level.dimension().location().toString();
        return LandMath.price(Config.LAND_BASE_PRICE.get(), Config.LAND_PERCENT_PER_OWNED.get(), owned, unlooted(level, px, pz),
                Config.LAND_LOOT_MULTIPLIER.get(),
                (LandRules.needsWarrant(dim) ? Config.WARRANT_PRICE_PER_CHUNK.get() : 0)
                        + (LandRules.needsLandWarrant(server, player) ? Config.PLUNDERER_WARRANT_PRICE_PER_CHUNK.get() : 0),
                Config.LAND_COMPOUND.get());
    }

    /** A checked purchase: the plots in order, each one's price, and the total; or why it can't happen. */
    public record Quote(List<long[]> plots, long total, String error) {
        boolean ok() { return error == null; }
    }

    public static Quote quote(ServerPlayer p, List<long[]> wanted) {
        var server = p.getServer();
        ServerLevel level = p.serverLevel();
        UUID me = p.getUUID();
        String dim = level.dimension().location().toString();
        Set<Long> want = new LinkedHashSet<>();
        for (long[] w : wanted) want.add(ChunkPos.asLong((int) w[0], (int) w[1]));
        if (want.isEmpty()) return new Quote(List.of(), 0, "Pick at least one chunk.");
        if (want.size() > Config.PLOTS_PER_PURCHASE.get()) return new Quote(List.of(), 0, "You can buy up to " + Config.PLOTS_PER_PURCHASE.get() + " chunks at once.");
        if (LandRules.needsWarrant(dim) && LandRules.warrantChunksLeft(server, me, dim) < want.size())
            return new Quote(List.of(), 0, "Land here needs a government warrant, and yours covers " + Math.max(0, LandRules.warrantChunksLeft(server, me, dim)) + " more chunk(s).");
        if (LandRules.needsLandWarrant(server, me) && LandRules.warrantChunksLeft(server, me, LandRules.LAND_WARRANT) < want.size())
            return new Quote(List.of(), 0, "Drifters need a land warrant from the government to buy land.");
        // Nearby first, so a far chunk is refused before anything about it is looked up (or generated)
        Set<Long> seeds = new HashSet<>(ownedCells(server, me).getOrDefault(dim, Set.of()));
        seeds.add(ChunkPos.asLong(cell(p.chunkPosition().x), cell(p.chunkPosition().z)));
        int reach = Config.PLOTS_MAX_AWAY.get();
        for (long k : want) {
            boolean close = false;
            for (long sd : seeds)
                if (Math.max(Math.abs(ChunkPos.getX(k) - ChunkPos.getX(sd)), Math.abs(ChunkPos.getZ(k) - ChunkPos.getZ(sd))) <= reach) { close = true; break; }
            if (!close) { // the price without looking at far chunks (unopened loot would only add to it)
                int owned = owned(server, me);
                long total = 0;
                for (long w : want) total += LandMath.price(Config.LAND_BASE_PRICE.get(), Config.LAND_PERCENT_PER_OWNED.get(), owned++, false,
                        Config.LAND_LOOT_MULTIPLIER.get(),
                        (LandRules.needsWarrant(dim) ? Config.WARRANT_PRICE_PER_CHUNK.get() : 0) + (LandRules.needsLandWarrant(server, me) ? Config.PLUNDERER_WARRANT_PRICE_PER_CHUNK.get() : 0),
                        Config.LAND_COMPOUND.get());
                return new Quote(List.of(), total, "The chunks have to be within " + reach + " chunks of where you're standing or land you own.");
            }
        }
        if (Config.PLOTS_NEARBY_ONLY.get()) {
            // Connected to where you stand or to land you own, through the picked plots themselves.
            Set<Long> reached = new HashSet<>();
            ArrayDeque<Long> q = new ArrayDeque<>();
            for (long k : want) if (seeds.contains(k) || touches(k, seeds)) { reached.add(k); q.add(k); }
            while (!q.isEmpty()) {
                long k = q.poll();
                for (long n : neighbours(k)) if (want.contains(n) && reached.add(n)) q.add(n);
            }
            if (reached.size() < want.size()) { // still show what they would cost, so the price is never hidden
                int owned = owned(server, me);
                long total = 0;
                for (long k : want) total += price(server, me, level, ChunkPos.getX(k), ChunkPos.getZ(k), owned++);
                return new Quote(List.of(), total, "The chunks have to touch the one you're standing in or land you own.");
            }
        }
        for (long k : want) {
            String why = blocked(server, me, level, ChunkPos.getX(k), ChunkPos.getZ(k));
            if (why == null) why = Outskirts.mayBuy(p, level, ChunkPos.getX(k), ChunkPos.getZ(k));
            if (why != null) return new Quote(List.of(), 0, why);
        }
        int owned = owned(server, me);
        List<long[]> out = new ArrayList<>();
        long total = 0;
        for (long k : want) {
            long pr = price(server, me, level, ChunkPos.getX(k), ChunkPos.getZ(k), owned++);
            out.add(new long[] {ChunkPos.getX(k), ChunkPos.getZ(k), pr});
            total += pr;
        }
        return new Quote(out, total, null);
    }

    private static long[] neighbours(long k) {
        int x = ChunkPos.getX(k), z = ChunkPos.getZ(k);
        return new long[] {ChunkPos.asLong(x + 1, z), ChunkPos.asLong(x - 1, z), ChunkPos.asLong(x, z + 1), ChunkPos.asLong(x, z - 1)};
    }

    private static boolean touches(long k, Set<Long> set) {
        for (long n : neighbours(k)) if (set.contains(n)) return true;
        return false;
    }

    public static String buy(ServerPlayer p, List<long[]> wanted) {
        if (!dev.neoplex.core.Gate.on) return "Land rules are off in this world.";
        var server = p.getServer();
        Quote q = quote(p, wanted);
        if (!q.ok()) return q.error();
        String below = dev.neoplex.core.bank.BankService.refuse(server, p.getUUID(), "buy land");
        if (below != null) return below;
        if (!Payments.canAfford(server, p, q.total(), Treasury.LAND))
            return "That costs " + Economies.fmt(q.total()) + ", and you can't afford it.";
        UUID me = p.getUUID();
        ServerLevel level = p.serverLevel();
        ResourceLocation dim = level.dimension().location();
        var mgr = Opac.api(server).getServerClaimsManager();
        PPData d = PPData.get(server);
        int bought = 0;
        long paid = 0;
        BUSY.set(true);
        try {
            for (long[] plot : q.plots()) {
                List<ChunkPos> cs = chunks((int) plot[0], (int) plot[1]);
                List<ChunkPos> done = new ArrayList<>();
                for (ChunkPos c : cs) {
                    if (mgr.get(dim, c.x, c.z) != null) break;
                    if (mgr.claim(dim, me, -1, c.x, c.z, false) == null) break;
                    done.add(c);
                }
                if (done.size() < cs.size()) { for (ChunkPos c : done) mgr.unclaim(dim, c.x, c.z); continue; }
                long price = plot[2];
                for (int i = 0; i < cs.size(); i++) {
                    long share = price / cs.size() + (i == 0 ? price % cs.size() : 0);
                    d.landPaid.put(PPData.chunkKey(dim.toString(), cs.get(i).x, cs.get(i).z), share);
                }
                if (LandRules.needsWarrant(dim.toString())) d.warrants.computeIfAbsent(me, k -> new HashMap<>()).merge(dim.toString(), -1, Integer::sum);
                if (LandRules.needsLandWarrant(server, me)) d.warrants.computeIfAbsent(me, k -> new HashMap<>()).merge(LandRules.LAND_WARRANT, -1, Integer::sum);
                bought++;
                paid += price;
            }
        } finally {
            BUSY.set(false);
            Outskirts.forget(); // claims made straight through the API skip the claim listener
        }
        if (paid > 0) Payments.chargeWithDebt(server, me, p, paid, Treasury.LAND, dev.neoplex.core.economy.Statement.Kind.LAND, bought, bought == 1 ? "Chunk" : "Chunks");
        d.setDirty();
        if (bought == 0) return "Couldn't claim that land.";
        return "Bought " + bought + (bought == 1 ? " chunk" : " chunks") + " for " + Economies.fmt(paid) + ". It's a Safe Zone now.";
    }

    /** Gives up the listed chunks the player owns; each refunds its share of what was paid. */
    public static String sellMany(ServerPlayer p, List<long[]> list) {
        if (!dev.neoplex.core.Gate.on) return "Land rules are off in this world.";
        var server = p.getServer();
        UUID me = p.getUUID();
        ResourceLocation dim = p.serverLevel().dimension().location();
        var mgr = Opac.api(server).getServerClaimsManager();
        List<ChunkPos> mine = new ArrayList<>();
        for (long[] c : list) {
            var claim = mgr.get(dim, (int) c[0], (int) c[1]);
            if (claim != null && me.equals(claim.getPlayerId())) mine.add(new ChunkPos((int) c[0], (int) c[1]));
        }
        if (mine.isEmpty()) return "You don't own any of those chunks.";
        long refund = release(server, me, dim, mine, true);
        return "Gave up " + mine.size() + (mine.size() == 1 ? " chunk" : " chunks") + ". It's Rogue Lands again." + (refund > 0 ? " Refund: " + Economies.fmt(refund) + "." : "");
    }

    /** Refund the player would get for giving up these chunks. */
    public static long refundFor(MinecraftServer server, String dim, List<long[]> list) {
        long paid = 0;
        for (long[] c : list) { Long v = PPData.get(server).landPaid.get(PPData.chunkKey(dim, (int) c[0], (int) c[1])); if (v != null) paid += v; }
        return LandMath.refund(paid, Config.LAND_DONATION_REFUND.get());
    }

    /** Unclaims the chunks and clears what was paid; with refund, half of it comes back as new money. */
    static long release(MinecraftServer server, UUID owner, ResourceLocation dim, List<ChunkPos> cs, boolean refund) {
        var mgr = Opac.api(server).getServerClaimsManager();
        PPData d = PPData.get(server);
        long paid = 0;
        var lands = Lands.touched(server, owner, dim, cs);
        BUSY.set(true);
        try {
            for (ChunkPos c : cs) {
                mgr.unclaim(dim, c.x, c.z);
                Long v = d.landPaid.remove(PPData.chunkKey(dim.toString(), c.x, c.z));
                if (v != null) paid += v;
            }
        } finally {
            BUSY.set(false);
            Outskirts.forget(); // claims made straight through the API skip the claim listener
        }
        Lands.tidy(server, owner, lands);
        d.setDirty();
        if (!refund) return 0;
        long back = LandMath.refund(paid, Config.LAND_DONATION_REFUND.get());
        if (back > 0) Treasury.create(server, Treasury.REFUND, owner, back, dev.neoplex.core.economy.Statement.Kind.REFUND, "Land");
        return back;
    }

    /** "menu" means what the player picked on the Land map (only the unowned or only the owned part); otherwise "x,z x,z ...". */
    public static List<long[]> picked(ServerPlayer p, String arg, boolean owned) {
        if (!arg.trim().equals("menu")) return parse(arg);
        List<long[]> all = PICKED.getOrDefault(p.getUUID(), List.of());
        PICKED.remove(p.getUUID());
        return owned ? owned(p, all) : all.stream().filter(c -> owner(p, c) == null).toList();
    }

    /** Those of these chunks that are the player's own. */
    public static List<long[]> owned(ServerPlayer p, List<long[]> chunks) { return chunks.stream().filter(c -> p.getUUID().equals(owner(p, c))).toList(); }

    private static UUID owner(ServerPlayer p, long[] c) {
        var claim = Opac.api(p.server).getServerClaimsManager().get(p.serverLevel().dimension().location(), (int) c[0], (int) c[1]);
        return claim == null ? null : claim.getPlayerId();
    }

    /** Parses "x,z x,z ..." (chunk coordinates). */
    public static List<long[]> parse(String s) {
        List<long[]> out = new ArrayList<>();
        for (String part : s.trim().split("[\\s;]+")) {
            String[] xz = part.split(",");
            if (xz.length != 2) continue;
            try { out.add(new long[] {Integer.parseInt(xz[0].trim()), Integer.parseInt(xz[1].trim())}); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    private Plots() {}
}

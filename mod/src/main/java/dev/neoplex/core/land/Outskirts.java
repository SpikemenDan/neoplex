package dev.neoplex.core.land;

import dev.neoplex.core.Gate;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.Consent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.server.player.config.PlayerConfig;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Outskirts: open land 1 chunk around a Settler's land and 2 around government land. Nobody's blocks there can be
 * blown up, burnt or flooded, and only the owner, their party and their workers can build, break or buy there. Anyone
 * else can buy it with the owner's yes. PvP stays on and chests stay open: it is not a Safe Zone.
 */
public final class Outskirts {
    public static final UUID GOVERNMENT = PlayerConfig.SERVER_CLAIM_UUID;
    static final int MAX_REACH = 2;
    private static final long CACHE_MS = 3000;
    private record Cached(long at, Set<UUID> owners) {}
    private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();

    /** Whose Outskirts this chunk is (several where they overlap), or an empty set. Claimed chunks are never Outskirts. */
    public static Set<UUID> owners(ServerLevel level, int cx, int cz) {
        if (!Gate.on) return Set.of();
        String key = level.dimension().location() + "|" + cx + "|" + cz;
        long now = System.currentTimeMillis();
        Cached c = CACHE.get(key);
        if (c != null && now - c.at < CACHE_MS) return c.owners;
        Set<UUID> out = compute(level, cx, cz);
        if (CACHE.size() > 50_000) CACHE.clear();
        CACHE.put(key, new Cached(now, out));
        return out;
    }

    public static Set<UUID> owners(ServerLevel level, BlockPos pos) {
        return owners(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    public static boolean is(ServerLevel level, BlockPos pos) {
        return !owners(level, pos).isEmpty();
    }

    private static Set<UUID> compute(ServerLevel level, int cx, int cz) {
        var mgr = Opac.api(level.getServer()).getServerClaimsManager();
        var dim = level.dimension().location();
        if (mgr.get(dim, cx, cz) != null) return Set.of();
        Set<UUID> out = new LinkedHashSet<>();
        PPData d = PPData.get(level.getServer());
        int settler = dev.neoplex.core.Config.OUTSKIRTS_SETTLER.get(), gov = dev.neoplex.core.Config.OUTSKIRTS_GOVERNMENT.get();
        int reach = Math.min(MAX_REACH, Math.max(settler, gov));
        for (int dx = -reach; dx <= reach; dx++)
            for (int dz = -reach; dz <= reach; dz++) {
                var claim = mgr.get(dim, cx + dx, cz + dz);
                if (claim == null) continue;
                UUID o = claim.getPlayerId();
                int dist = Math.max(Math.abs(dx), Math.abs(dz));
                if (GOVERNMENT.equals(o)) { if (dist <= gov) out.add(o); }
                else if (dist <= settler && d.players.containsKey(o) && d.player(o).status == Status.PROTECTED) out.add(o);
            }
        return out.isEmpty() ? Set.of() : Set.copyOf(out);
    }

    /** Claims changed or someone switched status: look again. */
    public static void forget() { CACHE.clear(); }

    /** True for the owner, their party, and for government land its officials and workers. Admins in creative too. */
    public static boolean belongs(ServerPlayer p, UUID owner) {
        MinecraftServer server = p.getServer();
        if (GOVERNMENT.equals(owner)) {
            return Government.roleOf(server, p.getUUID()) != null || PPData.get(server).employees.containsKey(p.getUUID());
        }
        return Opac.sameParty(server, p.getUUID(), owner);
    }

    /** Buying: the owner's party; for government land only the President or Infrastructure Minister (anyone else needs their yes). */
    static boolean mayBuyFor(ServerPlayer p, UUID owner) {
        if (GOVERNMENT.equals(owner)) return Government.can(p.getServer(), p.getUUID(), Role.Perm.LAND_WARRANTS);
        return Opac.sameParty(p.getServer(), p.getUUID(), owner);
    }

    /** May this player build and break here? */
    public static boolean mayBuild(ServerPlayer p, ServerLevel level, BlockPos pos) {
        if (p.isCreative() && p.hasPermissions(2)) return true;
        Set<UUID> os = owners(level, pos);
        if (os.isEmpty()) return true;
        for (UUID o : os) if (belongs(p, o)) return true;
        return false;
    }

    /** Why this player can't buy this chunk, or null. Everyone whose Outskirts it is has to agree. */
    public static String mayBuy(ServerPlayer p, ServerLevel level, int cx, int cz) {
        MinecraftServer server = p.getServer();
        Set<UUID> ask = Consent.missing(owners(level, cx, cz), o -> mayBuyFor(p, o) || allowed(server, o, p.getUUID()));
        return ask.isEmpty() ? null : "That's in the Outskirts of " + names(server, ask) + ". Ask them to let you buy there.";
    }

    /** The same for the government buying: every Settler whose Outskirts it is has to let the government buy. */
    static String mayGovernmentBuy(MinecraftServer server, ServerLevel level, int cx, int cz) {
        Set<UUID> ask = Consent.missing(owners(level, cx, cz), o -> GOVERNMENT.equals(o) || allowed(server, o, GOVERNMENT));
        return ask.isEmpty() ? null : "That's in the Outskirts of " + names(server, ask) + ". Ask them to let the government buy there.";
    }

    /** "Alex's land", "government land", or both. */
    public static String names(MinecraftServer server, Set<UUID> os) {
        List<String> n = new ArrayList<>();
        for (UUID o : os) n.add(GOVERNMENT.equals(o) ? "government land" : LandNames.owner(server, o) + "'s land");
        return String.join(" and ", n);
    }

    // ---- Who an owner lets buy in their Outskirts ----

    private static String ownerKey(UUID owner) { return owner.toString(); }

    public static List<UUID> allowedList(MinecraftServer server, UUID owner) {
        CompoundTag t = PPData.get(server).extra.getCompound("outskirtsOk");
        List<UUID> out = new ArrayList<>();
        for (Tag s : t.getList(ownerKey(owner), Tag.TAG_STRING)) {
            try { out.add(UUID.fromString(s.getAsString())); } catch (IllegalArgumentException ignored) {}
        }
        return out;
    }

    public static boolean allowed(MinecraftServer server, UUID owner, UUID buyer) {
        return allowedList(server, owner).contains(buyer);
    }

    /** Whose Outskirts this player speaks for: their own, and the government's if they may buy government land. */
    public static UUID speaksFor(ServerPlayer p, boolean government) {
        if (!government) return p.getUUID();
        return Government.can(p.getServer(), p.getUUID(), Role.Perm.LAND_WARRANTS) ? GOVERNMENT : null;
    }

    public static Component allow(ServerPlayer p, UUID buyer, String buyerName, boolean government, boolean yes) {
        UUID owner = speaksFor(p, government);
        if (owner == null) return Component.literal("Only the President or the Infrastructure Minister can decide for government land.");
        if (buyer.equals(p.getUUID()) && !government) return Component.literal("You can always buy in your own Outskirts.");
        PPData d = PPData.get(p.getServer());
        CompoundTag t = d.extra.getCompound("outskirtsOk");
        ListTag l = t.getList(ownerKey(owner), Tag.TAG_STRING);
        ListTag next = new ListTag();
        for (Tag s : l) if (!s.getAsString().equals(buyer.toString())) next.add(s);
        if (yes) next.add(StringTag.valueOf(buyer.toString()));
        t.put(ownerKey(owner), next);
        d.extra.put("outskirtsOk", t);
        d.setDirty();
        String whose = government ? "the government's Outskirts" : "your Outskirts";
        return Component.literal(yes ? buyerName + " can now buy land in " + whose + "." : buyerName + " can no longer buy land in " + whose + ".");
    }

    private Outskirts() {}
}

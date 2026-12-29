package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.opac.Opac;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Safe zones are claimed chunks (player, party or government land); everything else is a plunder zone.
 * No PvP damage to or from a player standing in a safe zone, and a short grace period after stepping out.
 */
public final class ZoneService {
    private static final Map<UUID, Boolean> IN_SAFE = new HashMap<>();
    private static final Map<UUID, Long> GRACE_UNTIL = new HashMap<>();

    public static boolean inSafeZone(ServerPlayer p) {
        return Opac.isSafeZone(p.serverLevel(), p.blockPosition());
    }

    public static boolean inSafeZone(net.minecraft.world.entity.Entity e) {
        return e.level() instanceof net.minecraft.server.level.ServerLevel l && Opac.isSafeZone(l, e.blockPosition());
    }

    public static boolean inGrace(ServerPlayer p) {
        Long until = GRACE_UNTIL.get(p.getUUID());
        return until != null && System.currentTimeMillis() < until;
    }

    /** A fight between two sides lasts this long after its last hit. */
    static final long FIGHT_MS = 15_000L;
    /** Fights in progress, by the pair of sides, to the time of their last hit. */
    private static final Map<String, Long> FIGHTS = new HashMap<>();

    private static String pair(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    /** Are these two sides in a fight that started outside the Safe Zones and had a hit in the last 15 seconds? */
    public static boolean fighting(UUID a, UUID b) {
        Long last = FIGHTS.get(pair(a, b));
        return last != null && System.currentTimeMillis() - last <= FIGHT_MS;
    }

    /** A hit landed between two sides: their fight goes on for another 15 seconds. */
    public static void hitLanded(UUID a, UUID b) {
        FIGHTS.put(pair(a, b), System.currentTimeMillis());
        if (FIGHTS.size() > 512) FIGHTS.values().removeIf(t -> System.currentTimeMillis() - t > FIGHT_MS);
    }

    /** Is this entity standing on its owner's own land, or their party's? */
    static boolean onOwnLand(net.minecraft.world.entity.Entity e, UUID owner) {
        if (!(e.level() instanceof net.minecraft.server.level.ServerLevel l)) return false;
        UUID land = Opac.owner(l, e.blockPosition());
        if (land == null) return false;
        return land.equals(owner) || Opac.sameParty(l.getServer(), land, owner);
    }

    /**
     * Should a hit between two players' sides be blocked? Each side is a player or something they own (a recruit,
     * a tamed wolf). No new fight can start in a Safe Zone, or on a player in their grace period. A fight that started
     * outside goes on when someone runs onto land that isn't theirs or their party's (government land included),
     * until 15 seconds pass without a hit. Your own land, or your party's, always protects you right away.
     * The attacking owner loses their own grace period.
     */
    public static boolean blocksSideHit(net.minecraft.world.entity.Entity victim, net.minecraft.world.entity.Entity attacker, UUID attackerOwner) {
        GRACE_UNTIL.remove(attackerOwner);
        UUID victimOwner = Owners.of(victim);
        boolean safe = inSafeZone(victim) || inSafeZone(attacker) || (victim instanceof ServerPlayer p && inGrace(p));
        if (!safe) return false;
        if (victimOwner == null || !fighting(victimOwner, attackerOwner)) return true; // no fight going: protected
        return onOwnLand(victim, victimOwner) || onOwnLand(attacker, attackerOwner); // home land always protects
    }

    /** Called every 10 ticks per player to spot zone changes. */
    public static void tick(ServerPlayer p) {
        boolean safe = inSafeZone(p);
        Boolean was = IN_SAFE.put(p.getUUID(), safe);
        if (was == null || was == safe) return;
        if (safe) {
            GRACE_UNTIL.remove(p.getUUID());
        } else {
            GRACE_UNTIL.put(p.getUUID(), System.currentTimeMillis() + Config.GRACE_SECONDS.get() * 1000L); // LandNames tells them
        }
    }

    public static void forget(UUID id) {
        IN_SAFE.remove(id);
        GRACE_UNTIL.remove(id);
        String s = id.toString();
        FIGHTS.keySet().removeIf(k -> k.contains(s));
    }

    private ZoneService() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        IN_SAFE.clear();
        GRACE_UNTIL.clear();
        FIGHTS.clear();
    }
}

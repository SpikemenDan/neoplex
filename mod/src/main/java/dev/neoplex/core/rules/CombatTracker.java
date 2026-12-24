package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Remembers recent PvP so logouts, status switches and kill credit can use it. Memory only: a restart clears it. */
public final class CombatTracker {
    private record Hit(long atMillis, UUID attacker) {}

    private static final Map<UUID, Hit> LAST_HIT = new HashMap<>();
    private static final Map<UUID, Long> LAST_ATTACK = new HashMap<>();

    /** The player behind a damage source: melee, arrows, tridents, and anything else that reports an owner. */
    public static ServerPlayer pvpAttacker(DamageSource source, ServerPlayer victim) {
        if (source.getEntity() instanceof ServerPlayer attacker && attacker != victim) return attacker;
        return null;
    }

    /**
     * For a hit on any living entity: the two players whose sides are fighting, as {victimOwner, attackerOwner},
     * or null if it isn't one player's side hitting another's (wild mobs, own recruits, self-damage).
     */
    public static UUID[] sides(DamageSource source, net.minecraft.world.entity.Entity victim) {
        // Attacker first: most damage (falls, fire, mobs hitting mobs) has no owned attacker, so the victim lookup is skipped.
        UUID a = Owners.of(source.getEntity());
        if (a == null) return null;
        UUID v = Owners.of(victim);
        if (v == null || v.equals(a)) return null;
        return new UUID[]{v, a};
    }

    public static void recordHit(ServerPlayer victim, ServerPlayer attacker) {
        long now = System.currentTimeMillis();
        LAST_HIT.put(victim.getUUID(), new Hit(now, attacker.getUUID()));
        LAST_ATTACK.put(attacker.getUUID(), now);
    }

    private static final java.util.Map<UUID, Long> TAGGED_UNTIL = new java.util.HashMap<>();

    /** Marks a player as in a fight for {@code seconds} (used for robbers). */
    public static void tag(UUID id, int seconds) {
        TAGGED_UNTIL.merge(id, System.currentTimeMillis() + seconds * 1000L, Math::max);
    }

    public static boolean isTagged(UUID id) {
        long window = Config.COMBAT_TAG_SECONDS.get() * 1000L;
        long now = System.currentTimeMillis();
        if (TAGGED_UNTIL.getOrDefault(id, 0L) > now) return true;
        Hit h = LAST_HIT.get(id);
        Long a = LAST_ATTACK.get(id);
        return (h != null && now - h.atMillis <= window) || (a != null && now - a <= window);
    }

    /** Who last hurt this player within the combat window (for kill credit on combat logs and odd deaths). */
    public static UUID recentAttacker(UUID victim) {
        Hit h = LAST_HIT.get(victim);
        if (h == null || System.currentTimeMillis() - h.atMillis > Config.COMBAT_TAG_SECONDS.get() * 1000L) return null;
        return h.attacker;
    }

    public static void clear(UUID id) {
        LAST_HIT.remove(id);
        LAST_ATTACK.remove(id);
        TAGGED_UNTIL.remove(id); // a robber's fight tag ends with their death
    }

    private CombatTracker() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        LAST_HIT.clear();
        LAST_ATTACK.clear();
        TAGGED_UNTIL.clear();
    }
}

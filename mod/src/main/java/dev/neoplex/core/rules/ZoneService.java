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
    /** A fight between two sides: when it was last hit, and which players, recruits and pets took part. */
    private static final class Fight {
        long last;
        final java.util.Set<UUID> fighters = new java.util.HashSet<>();
    }
    /** Fights in progress, by the pair of sides. */
    private static final Map<String, Fight> FIGHTS = new HashMap<>();

    private static String pair(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    /** Are these two sides in a fight with a hit in the last 15 seconds? */
    public static boolean fighting(UUID a, UUID b) {
        Fight f = FIGHTS.get(pair(a, b));
        return f != null && System.currentTimeMillis() - f.last <= FIGHT_MS;
    }

    /** Did both of these entities themselves take part in that fight? Bystanders, pets included, never do. */
    static boolean bothFought(UUID a, UUID b, net.minecraft.world.entity.Entity victim, net.minecraft.world.entity.Entity attacker) {
        Fight f = FIGHTS.get(pair(a, b));
        return f != null && victim != null && attacker != null
                && f.fighters.contains(victim.getUUID()) && f.fighters.contains(attacker.getUUID());
    }

    /** A hit landed between two sides: their fight goes on for another 15 seconds, and both entities are in it. */
    public static void hitLanded(UUID a, UUID b, net.minecraft.world.entity.Entity victim, net.minecraft.world.entity.Entity attacker) {
        long now = System.currentTimeMillis();
        Fight f = FIGHTS.get(pair(a, b));
        if (f == null || now - f.last > FIGHT_MS) { f = new Fight(); FIGHTS.put(pair(a, b), f); } // a new fight starts fresh
        f.last = now;
        if (victim != null) f.fighters.add(victim.getUUID());
        if (attacker != null) f.fighters.add(attacker.getUUID());
        if (FIGHTS.size() > 512) FIGHTS.values().removeIf(x -> now - x.last > FIGHT_MS);
    }

    /** Someone died: a dead player's fights end, and a dead recruit or pet leaves its fights. */
    public static void died(net.minecraft.world.entity.Entity e) {
        UUID id = e.getUUID();
        if (e instanceof ServerPlayer) { String s = id.toString(); FIGHTS.keySet().removeIf(k -> k.contains(s)); }
        else FIGHTS.values().forEach(f -> f.fighters.remove(id));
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
        if (!bothFought(victimOwner, attackerOwner, victim, attacker)) return true; // bystanders and pets left out stay protected
        return onOwnLand(victim, victimOwner) || onOwnLand(attacker, attackerOwner); // home land always protects
    }

    /** Big Cannons shots: what the shell, its blast and its fragments do. */
    private static final net.minecraft.tags.TagKey<net.minecraft.world.damagesource.DamageType> CANNON_SHOTS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.DAMAGE_TYPE, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("neoplexcore", "cannon_shots"));

    /**
     * Is this a player, or a recruit or pet of one, that a cannon shot may not hurt: in a Safe Zone, or in their grace
     * period? Big Cannons never says who fired, so a fight that started outside makes no difference here.
     */
    public static boolean safeFromCannons(net.minecraft.world.entity.Entity e) {
        return dev.neoplex.core.Gate.on && !e.level().isClientSide() && Owners.of(e) != null && (inSafeZone(e) || (e instanceof ServerPlayer p && inGrace(p)));
    }

    public static boolean blocksCannonShot(net.minecraft.world.entity.Entity victim, net.minecraft.world.damagesource.DamageSource source) {
        return source.is(CANNON_SHOTS) && safeFromCannons(victim);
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

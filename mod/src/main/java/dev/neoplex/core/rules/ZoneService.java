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

    /** Should this PvP hit be blocked? Attacking ends your own grace period. */
    public static boolean blocksPvp(ServerPlayer victim, ServerPlayer attacker) {
        GRACE_UNTIL.remove(attacker.getUUID());
        return inSafeZone(victim) || inSafeZone(attacker) || inGrace(victim);
    }

    /**
     * Should a hit between two players' sides be blocked? Each side is a player or something they own (a recruit,
     * a tamed wolf). Blocked when either entity stands in a safe zone, or the victim is a player in their grace
     * period. The attacking owner loses their own grace period.
     */
    public static boolean blocksSideHit(net.minecraft.world.entity.Entity victim, net.minecraft.world.entity.Entity attacker, UUID attackerOwner) {
        GRACE_UNTIL.remove(attackerOwner);
        return inSafeZone(victim) || inSafeZone(attacker) || (victim instanceof ServerPlayer p && inGrace(p));
    }

    /** Called every 10 ticks per player to spot zone changes. */
    public static void tick(ServerPlayer p) {
        boolean safe = inSafeZone(p);
        Boolean was = IN_SAFE.put(p.getUUID(), safe);
        if (was == null || was == safe) return;
        if (safe) {
            GRACE_UNTIL.remove(p.getUUID());
            p.displayClientMessage(Component.literal("Safe zone").withStyle(ChatFormatting.GREEN), true);
        } else {
            int s = Config.GRACE_SECONDS.get();
            GRACE_UNTIL.put(p.getUUID(), System.currentTimeMillis() + s * 1000L);
            p.displayClientMessage(Component.literal("Rogue Lands: " + s + "s grace").withStyle(ChatFormatting.RED), true);
        }
    }

    public static void forget(UUID id) {
        IN_SAFE.remove(id);
        GRACE_UNTIL.remove(id);
    }

    private ZoneService() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        IN_SAFE.clear();
        GRACE_UNTIL.clear();
    }
}

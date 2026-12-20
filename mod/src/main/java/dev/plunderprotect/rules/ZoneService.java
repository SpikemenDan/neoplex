package dev.plunderprotect.rules;

import dev.plunderprotect.Config;
import dev.plunderprotect.opac.Opac;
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

    public static boolean inGrace(ServerPlayer p) {
        Long until = GRACE_UNTIL.get(p.getUUID());
        return until != null && System.currentTimeMillis() < until;
    }

    /** Should this PvP hit be blocked? Attacking ends your own grace period. */
    public static boolean blocksPvp(ServerPlayer victim, ServerPlayer attacker) {
        GRACE_UNTIL.remove(attacker.getUUID());
        return inSafeZone(victim) || inSafeZone(attacker) || inGrace(victim);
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
            p.displayClientMessage(Component.literal("Plunder zone: " + s + "s grace").withStyle(ChatFormatting.RED), true);
        }
    }

    public static void forget(UUID id) {
        IN_SAFE.remove(id);
        GRACE_UNTIL.remove(id);
    }

    private ZoneService() {}
}

package dev.neoplex.core;

import dev.neoplex.core.opac.Opac;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;

/**
 * Ships in Rogue Zones can be broken, shot down and looted, even when claimed with AeroClaims. Ships in safe zones
 * keep AeroClaims' protection. A ship is in a Rogue Zone when the world spot it's flying over isn't claimed land.
 * Reflection on AeroClaims' Sable helpers, so nothing breaks if either mod is missing.
 */
public final class AeroCompat {
    private static Method isOnShip, getShipAt, getShipWorldPos;
    private static boolean looked;

    private static synchronized void lookUp() {
        if (looked) return;
        looked = true;
        try {
            Class<?> u = Class.forName("com.mapter.aeroclaims.sublevel.SableShipUtils");
            isOnShip = u.getMethod("isOnShip", Level.class, BlockPos.class);
            getShipAt = u.getMethod("getShipAt", Level.class, BlockPos.class);
            getShipWorldPos = u.getMethod("getShipWorldPos", Class.forName("dev.ryanhcode.sable.companion.SubLevelAccess"));
        } catch (ReflectiveOperationException | LinkageError e) {
            isOnShip = null;
        }
    }

    /** True when AeroClaims protection should be ignored at pos (a ship block or a world position). */
    public static boolean inRogueZone(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || !Config.ROGUE_SHIPS_UNPROTECTED.get()) return false;
        lookUp();
        BlockPos world = pos;
        if (isOnShip != null) {
            try {
                if ((Boolean) isOnShip.invoke(null, level, pos)) {
                    Object ship = getShipAt.invoke(null, level, pos);
                    double[] w = ship == null ? null : (double[]) getShipWorldPos.invoke(null, ship);
                    if (w == null || w.length < 3) return false;
                    world = BlockPos.containing(w[0], w[1], w[2]);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }
        return !Opac.isSafeZone(sl, world);
    }

    private AeroCompat() {}
}

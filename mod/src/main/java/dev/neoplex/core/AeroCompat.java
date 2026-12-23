package dev.neoplex.core;

import dev.neoplex.core.opac.Opac;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.UUID;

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

    private static Method getClaimAt, getOwner, isActive, getShipId;
    private static boolean lookedClaims;

    /** The AeroClaims owner of the claimed ship at pos, or null if pos isn't part of an active claimed ship. */
    public static UUID shipOwner(ServerLevel level, BlockPos pos) {
        synchronized (AeroCompat.class) {
            if (!lookedClaims) {
                lookedClaims = true;
                try {
                    Class<?> cm = Class.forName("com.mapter.aeroclaims.claim.ClaimManager");
                    Class<?> c = Class.forName("com.mapter.aeroclaims.claim.Claim");
                    getClaimAt = cm.getMethod("getClaimAtWithMargin", ServerLevel.class, BlockPos.class);
                    getOwner = c.getMethod("getOwner");
                    isActive = c.getMethod("isActive");
                    getShipId = c.getMethod("getShipId");
                } catch (ReflectiveOperationException | LinkageError e) {
                    getClaimAt = null;
                }
            }
        }
        if (getClaimAt == null) return null;
        try {
            Object claim = getClaimAt.invoke(null, level, pos);
            if (claim == null || !(Boolean) isActive.invoke(claim)) return null;
            return (UUID) getOwner.invoke(claim);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The AeroClaims ship id of the active claimed ship at pos, or null. */
    public static String shipId(ServerLevel level, BlockPos pos) {
        if (shipOwner(level, pos) == null || getShipId == null) return null;
        try {
            Object claim = getClaimAt.invoke(null, level, pos);
            Object id = claim == null ? null : getShipId.invoke(claim);
            return id == null ? null : id.toString();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** True when pos is a block of a ship (claimed or not). */
    public static boolean isShip(Level level, BlockPos pos) {
        lookUp();
        if (isOnShip == null) return false;
        try {
            return (Boolean) isOnShip.invoke(null, level, pos);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** The world position a ship block is over, the position itself for a world block, or null if unknown. */
    public static BlockPos worldPos(Level level, BlockPos pos) {
        lookUp();
        if (isOnShip == null) return pos;
        try {
            if (!(Boolean) isOnShip.invoke(null, level, pos)) return pos;
            Object ship = getShipAt.invoke(null, level, pos);
            double[] w = ship == null ? null : (double[]) getShipWorldPos.invoke(null, ship);
            return w == null || w.length < 3 ? null : BlockPos.containing(w[0], w[1], w[2]);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** True when AeroClaims protection should be ignored at pos (a ship block or a world position). */
    public static boolean inRogueZone(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || !Config.ROGUE_SHIPS_UNPROTECTED.get()) return false;
        BlockPos world = worldPos(level, pos);
        return world != null && !Opac.isSafeZone(sl, world);
    }

    /**
     * Removes the AeroClaims claim of the ship at pos, the way AeroClaims' own admin unclaim does (release the
     * owner's claim and forceload slots, then drop the claim). Returns the old owner, or null if there was none.
     */
    public static UUID unclaim(ServerLevel level, BlockPos pos) {
        UUID owner = shipOwner(level, pos);
        if (owner == null) return null;
        try {
            Object claim = getClaimAt.invoke(null, level, pos);
            BlockPos center = (BlockPos) claim.getClass().getMethod("getCenter").invoke(claim);
            Class<?> acm = Class.forName("com.mapter.aeroclaims.claim.AeroClaimManager");
            acm.getMethod("releaseAllClaimsForBlock", ServerLevel.class, UUID.class, BlockPos.class).invoke(null, level, owner, center);
            acm.getMethod("releaseAllForceloadsForBlock", ServerLevel.class, UUID.class, BlockPos.class).invoke(null, level, owner, center);
            Class.forName("com.mapter.aeroclaims.claim.ClaimManager").getMethod("removeClaim", ServerLevel.class, BlockPos.class).invoke(null, level, center);
            return owner;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            dev.neoplex.core.NeoplexCore.LOGGER.warn("Couldn't remove a ship claim at {}", pos, e);
            return null;
        }
    }

    private AeroCompat() {}
}

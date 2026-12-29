package dev.neoplex.core.land;

import dev.neoplex.core.AeroCompat;
import dev.neoplex.core.Gate;
import dev.neoplex.core.opac.Opac;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Ground and buildings in Safe Zones and their Outskirts that cannon fire and pirate encounters may never change. */
public final class SafeTerrain {
    /**
     * True for a world block on claimed land or in its Outskirts. Ship blocks are left to AeroClaims, so a pirate ship over a town can still
     * be shot down.
     */
    public static boolean isProtected(Level level, BlockPos pos) {
        return Gate.on && level instanceof ServerLevel l && (Opac.isSafeZone(l, pos) || Outskirts.is(l, pos)) && !AeroCompat.isShip(level, pos);
    }

    /** True when any chunk within this many blocks of pos is claimed. */
    public static boolean near(ServerLevel level, BlockPos pos, int blocks) {
        if (!Gate.on) return false;
        for (int x = (pos.getX() - blocks) >> 4; x <= (pos.getX() + blocks) >> 4; x++)
            for (int z = (pos.getZ() - blocks) >> 4; z <= (pos.getZ() + blocks) >> 4; z++)
                if (Opac.isSafeZone(level, new BlockPos(x << 4, pos.getY(), z << 4))) return true;
        return false;
    }

    private SafeTerrain() {}
}

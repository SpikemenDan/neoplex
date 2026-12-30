package dev.neoplex.fixes.client.map;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * When Xaero's maps switch to their cave view, and at which height. By default any 3x3 roof does it, so the map turns
 * black in a house and flips back outside. And the height follows every jump and low ceiling: the map keeps one picture
 * per 16 blocks of height, so near such a line it jumped between a drawn picture and a half-empty one.
 * One of these per map, since each asks on its own.
 */
public final class CaveView {
    /** Xaero's value for "no cave view". */
    private static final int SURFACE = Integer.MAX_VALUE;
    /** Columns looked at around the player: every STEP blocks, REACH blocks out. */
    private static final int REACH = 16, STEP = 4;
    /** Share of those columns with ground overhead to enter the cave view, and to stay in it. */
    private static final float ENTER = 0.6f, STAY = 0.45f;
    /** How far the height may drift before the map follows: a jump up, or two steps down. */
    private static final int UP = 1, DOWN = 2;
    /** Look again this often while standing still, since land may still be loading in. */
    private static final long AGAIN_MS = 1000;

    private Level level;
    private BlockPos checked;
    private long checkedAt;
    private boolean underground;
    private int held = SURFACE;

    /** What Xaero should use instead of the cave start it worked out for a player at this spot. */
    public int steady(Level world, double x, double y, double z, int start) {
        if (world.dimensionType().hasCeiling()) return start;
        if (world != level) { level = world; checked = null; underground = false; held = SURFACE; }
        if (start == SURFACE || !underground(world, BlockPos.containing(x, y, z))) return held = SURFACE;
        if (held == SURFACE || start - held > UP || held - start > DOWN) held = start;
        return held;
    }

    private boolean underground(Level world, BlockPos feet) {
        long now = System.currentTimeMillis();
        if (feet.equals(checked) && now - checkedAt < AGAIN_MS) return underground;
        checked = feet;
        checkedAt = now;
        int seen = 0, covered = 0, head = feet.getY() + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -REACH; dx <= REACH; dx += STEP) {
            for (int dz = -REACH; dz <= REACH; dz += STEP) {
                int x = feet.getX() + dx, z = feet.getZ() + dz;
                if (!(world.getChunk(x >> 4, z >> 4) instanceof LevelChunk chunk) || chunk.isEmpty()) continue;
                seen++;
                for (int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15); y > head; y--) {
                    if (!ground(chunk.getBlockState(pos.set(x, y, z)))) continue;
                    covered++;
                    break;
                }
            }
        }
        return underground = seen > 0 && covered >= seen * (underground ? STAY : ENTER);
    }

    /** Trees, water and glass overhead don't make a cave. */
    private static boolean ground(BlockState state) {
        return state.canOcclude() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES);
    }
}

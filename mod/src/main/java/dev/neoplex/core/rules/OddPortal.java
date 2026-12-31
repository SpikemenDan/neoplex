package dev.neoplex.core.rules;

import net.minecraft.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;

import java.util.List;
import java.util.Optional;

/**
 * A Nether portal that isn't a rectangle: any opening that frame blocks close off on all sides. The game's own
 * rectangle check always runs first, so this only decides about shapes the game would turn down.
 */
public final class OddPortal extends PortalShape {
    private final LevelAccessor level;
    private final Direction.Axis axis;
    private final List<BlockPos> opening;

    private OddPortal(LevelAccessor level, BlockPos pos, Direction.Axis axis, List<BlockPos> opening) {
        super(level, pos, axis);
        this.level = level;
        this.axis = axis;
        this.opening = opening;
    }

    /** The odd portal that fire at this place would light, trying the given direction first. A player has to fit in it somewhere. */
    public static Optional<PortalShape> toLight(LevelAccessor level, BlockPos pos, Direction.Axis first) {
        for (var axis : new Direction.Axis[]{first, first == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X}) {
            var found = PortalFill.closed((x, y) -> {
                var at = at(pos, axis, x, y);
                if (!loaded(level, at)) return PortalFill.Cell.OTHER;
                var state = level.getBlockState(at);
                return state.isAir() || state.is(BlockTags.FIRE) ? PortalFill.Cell.OPEN : frameOrOther(level, at, state);
            });
            if (found != null && PortalFill.landing(found, 2) != null)
                return Optional.of(new OddPortal(level, pos, axis, found.stream().map(s -> at(pos, axis, s.x(), s.y())).toList()));
        }
        return Optional.empty();
    }

    /** Whether the lit portal this block belongs to is still closed off by frame. Land that isn't loaded counts as fine. */
    public static boolean holds(LevelAccessor level, BlockPos pos, Direction.Axis axis) { return lit(level, pos, axis) != null; }

    private static List<PortalFill.Spot> lit(LevelAccessor level, BlockPos pos, Direction.Axis axis) {
        return PortalFill.closed((x, y) -> {
            // The block that asks may not be placed back yet, and it is portal by definition
            if (x == 0 && y == 0) return PortalFill.Cell.OPEN;
            var at = at(pos, axis, x, y);
            if (!loaded(level, at)) return PortalFill.Cell.FRAME;
            var state = level.getBlockState(at);
            return state.is(Blocks.NETHER_PORTAL) && state.getValue(NetherPortalBlock.AXIS) == axis ? PortalFill.Cell.OPEN : frameOrOther(level, at, state);
        });
    }

    /** Where to come out of a portal: the part the game picked if the portal is a rectangle, else a part with a floor to stand on. */
    public static BlockUtil.FoundRectangle landing(LevelAccessor level, BlockUtil.FoundRectangle picked, float tall) {
        var state = level.getBlockState(picked.minCorner);
        if (!state.is(Blocks.NETHER_PORTAL)) return picked;
        var axis = state.getValue(NetherPortalBlock.AXIS);
        var opening = lit(level, picked.minCorner, axis);
        if (opening == null || opening.size() == picked.axis1Size * picked.axis2Size) return picked;
        var best = PortalFill.landing(opening, Math.max(2, (int) Math.ceil(tall)));
        return best == null ? picked : new BlockUtil.FoundRectangle(at(picked.minCorner, axis, best.x(), best.y()), best.width(), best.height());
    }

    private static PortalFill.Cell frameOrOther(LevelAccessor level, BlockPos at, BlockState state) {
        return state.isPortalFrame(level, at) ? PortalFill.Cell.FRAME : PortalFill.Cell.OTHER;
    }

    private static boolean loaded(LevelAccessor level, BlockPos at) {
        return level.hasChunk(SectionPos.blockToSectionCoord(at.getX()), SectionPos.blockToSectionCoord(at.getZ()));
    }

    private static BlockPos at(BlockPos from, Direction.Axis axis, int x, int y) {
        return axis == Direction.Axis.X ? from.offset(x, y, 0) : from.offset(0, y, x);
    }

    @Override public boolean isValid() { return true; }

    @Override public boolean isComplete() { return holds(level, opening.getFirst(), axis); }

    @Override
    public void createPortalBlocks() {
        var portal = Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis);
        for (var at : opening) level.setBlock(at, portal, 18);
    }
}

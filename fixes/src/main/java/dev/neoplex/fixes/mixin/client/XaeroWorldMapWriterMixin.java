package dev.neoplex.fixes.mixin.client;

import dev.neoplex.fixes.client.map.ExploredCaves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import xaero.map.MapWriter;
import xaero.map.region.MapBlock;

/** The world map's cave view only draws caves the player has explored. The minimap shows the same picture. */
@Mixin(value = MapWriter.class, remap = false)
public abstract class XaeroWorldMapWriterMixin {
    @Redirect(method = "loadPixel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState neoplex$exploredOnly(LevelChunk chunk, BlockPos local, Level world, Registry<Block> blocks, MapBlock pixel, MapBlock current,
                                            LevelChunk same, int insideX, int insideZ, int highY, int lowY, boolean cave) {
        return cave ? ExploredCaves.shown(world, chunk, local) : chunk.getBlockState(local);
    }
}

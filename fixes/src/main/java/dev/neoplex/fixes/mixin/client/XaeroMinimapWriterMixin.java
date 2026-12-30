package dev.neoplex.fixes.mixin.client;

import dev.neoplex.fixes.client.map.ExploredCaves;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import xaero.common.minimap.write.MinimapWriter;

/** The same for the minimap when it draws caves by itself instead of using the world map's picture. */
@Mixin(value = MinimapWriter.class, remap = false)
public abstract class XaeroMinimapWriterMixin {
    @Redirect(method = "findBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState neoplex$exploredOnly(LevelChunk chunk, BlockPos local, Level world, LevelChunk same, int insideX, int insideZ,
                                            int highY, int lowY, int caveStart) {
        return caveStart != Integer.MAX_VALUE ? ExploredCaves.shown(world, chunk, local) : chunk.getBlockState(local);
    }
}

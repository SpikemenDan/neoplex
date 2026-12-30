package dev.neoplex.fixes.mixin.client;

import dev.neoplex.fixes.client.map.ExploredCaves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import xaero.map.file.worldsave.WorldDataReader;
import xaero.map.region.MapBlock;
import xaero.map.region.OverlayBuilder;

/** In single-player the world map reads caves straight from the world's save, so it needs the same check. */
@Mixin(value = WorldDataReader.class, remap = false)
public abstract class XaeroWorldSaveReaderMixin {
    @ModifyVariable(method = "buildPixel", at = @At("HEAD"), argsOnly = true)
    private BlockState neoplex$exploredOnly(BlockState state, MapBlock pixel, BlockState same, int x, int h, int z, int column, byte light,
                                            byte skyLight, ResourceKey<Biome> biome, boolean cave, boolean fullCave, OverlayBuilder overlays,
                                            ServerLevel world, Registry<Block> blocks, BlockPos.MutableBlockPos pos) {
        return cave ? ExploredCaves.shown(world, state, pos.getX(), pos.getY(), pos.getZ(), skyLight) : state;
    }
}

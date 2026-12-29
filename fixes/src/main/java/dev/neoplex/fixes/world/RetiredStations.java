package dev.neoplex.fixes.world;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * The pack has one cooking pot and one cutting board, Farmer's Delight's. The other mods' stations lost their recipes,
 * so any that is still around turns into the working one when a player places or right-clicks it.
 */
public final class RetiredStations {
    private static final String POT = "farmersdelight:cooking_pot";
    private static final String BOARD = "farmersdelight:cutting_board";
    private static final Map<String, String> SWAPS = Map.of(
            "farm_and_charm:cooking_pot", POT,
            "candlelight:cooking_pot", POT,
            "bakery:small_cooking_pot", POT,
            "meadow:cookpot", POT,
            "farm_and_charm:cutting_board", BOARD);

    private RetiredStations() {
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            swap(level, event.getPos());
        }
    }

    /** Runs after claim protection, which cancels the click first. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (event.getEntity().isSpectator() || replacement(level.getBlockState(event.getPos())) == null
                || event.getEntity().isSecondaryUseActive() && !event.getItemStack().isEmpty()) {
            return;
        }
        if (!level.isClientSide) {
            swap(level, event.getPos());
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }

    /** Registered on the mod bus. */
    public static void hideFromCreative(BuildCreativeModeTabContentsEvent event) {
        for (String id : SWAPS.keySet()) {
            BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).ifPresent(
                    item -> event.remove(new ItemStack(item), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS));
        }
    }

    /** Whatever is inside pops out, because the old station drops its contents when it's replaced. */
    private static void swap(Level level, BlockPos pos) {
        BlockState old = level.getBlockState(pos);
        Block block = replacement(old);
        if (block == null) {
            return;
        }
        BlockState state = block.defaultBlockState();
        if (old.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.trySetValue(BlockStateProperties.HORIZONTAL_FACING, old.getValue(BlockStateProperties.HORIZONTAL_FACING));
        }
        level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(state, level, pos));
    }

    private static Block replacement(BlockState state) {
        String id = SWAPS.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        return id == null ? null : BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElse(null);
    }
}

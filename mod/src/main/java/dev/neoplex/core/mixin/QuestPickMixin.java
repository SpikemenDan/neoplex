package dev.neoplex.core.mixin;

import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Berries, tomatoes, honeycomb and the like picked off a block count for quests. A block that breaks is counted by its drops event. */
@Mixin(Block.class)
public abstract class QuestPickMixin {
    @Shadow private static List<ItemEntity> capturedDrops;

    @Inject(method = "popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
    private static void neoplex$picked(Level level, BlockPos pos, ItemStack stack, CallbackInfo ci) {
        if (capturedDrops == null) QuestHarvest.picked(level, pos, stack);
    }

    @Inject(method = "popResourceFromFace", at = @At("HEAD"))
    private static void neoplex$pickedFromSide(Level level, BlockPos pos, Direction side, ItemStack stack, CallbackInfo ci) {
        if (capturedDrops == null) QuestHarvest.picked(level, pos, stack);
    }
}

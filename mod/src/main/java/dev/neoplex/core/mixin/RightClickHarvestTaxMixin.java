package dev.neoplex.core.mixin;

import dev.neoplex.core.Config;
import dev.neoplex.core.gov.FarmTax;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

/** Crops harvested with Right Click Harvest pay the same farm tax as breaking them. Does nothing without that mod. */
@Pseudo
@Mixin(targets = "io.github.jamalam360.rightclickharvest.RightClickHarvest", remap = false)
public abstract class RightClickHarvestTaxMixin {
    @Redirect(method = "dropStacks", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private static List<ItemStack> neoplex$farmTax(BlockState state, ServerLevel level, BlockPos pos, BlockEntity be, Entity entity, ItemStack tool) {
        List<ItemStack> drops = Block.getDrops(state, level, pos, be, entity, tool);
        if (!dev.neoplex.core.Gate.on || !FarmTax.isCrop(state)) return drops;
        double rate = Config.TAX_CROPS.get();
        if (rate <= 0) return drops;
        List<ItemStack> out = new ArrayList<>(drops.size());
        for (ItemStack st : drops) { ItemStack left = FarmTax.take(level, pos, st, rate); if (!left.isEmpty()) out.add(left); }
        return out;
    }
}

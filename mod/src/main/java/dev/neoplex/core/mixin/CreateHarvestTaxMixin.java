package dev.neoplex.core.mixin;

import dev.neoplex.core.gov.FarmTax;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Consumer;

/** Crops that Create machines harvest on a player's claim pay the same farm tax as hand farming, and count for its owner's quests. */
@Pseudo
@Mixin(targets = "com.simibubi.create.foundation.utility.BlockHelper", remap = false)
public abstract class CreateHarvestTaxMixin {
    @ModifyVariable(method = "destroyBlockAs", at = @At("HEAD"), argsOnly = true, require = 0)
    private static Consumer<ItemStack> neoplex$farmTax(Consumer<ItemStack> out, Level level, BlockPos pos, Player player, ItemStack tool, float chance, Consumer<ItemStack> same) {
        if (!dev.neoplex.core.Gate.on) return out;
        return FarmTax.machineDrops(level, pos, dev.neoplex.core.quest.QuestHarvest.machine(level, pos, player, out));
    }
}

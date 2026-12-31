package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Hands-on Fishing hands over a catch by itself, without the game's fishing event. */
@Pseudo
@Mixin(targets = "com.pockyl.handson_fishing.tackle.Landing", remap = false)
public abstract class QuestFishMixin {
    @Inject(method = "give", at = @At("HEAD"), require = 0)
    private static void neoplex$caught(CallbackInfoReturnable<?> cir, @Local(argsOnly = true) Player angler, @Local(argsOnly = true, ordinal = 0) List<ItemStack> caught) {
        QuestHarvest.caught(angler, caught);
    }
}

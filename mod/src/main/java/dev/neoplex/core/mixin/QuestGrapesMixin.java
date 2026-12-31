package dev.neoplex.core.mixin;

import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Let's Do drops grapes picked from a vine through its own code. */
@Pseudo
@Mixin(targets = "net.satisfy.foundation.util.LibUtil", remap = false)
public abstract class QuestGrapesMixin {
    @Inject(method = "popResourceFromFace", at = @At("HEAD"), require = 0)
    private static void neoplex$picked(Level level, BlockPos pos, Direction side, ItemStack stack, CallbackInfo ci) {
        QuestHarvest.picked(level, pos, stack);
    }
}

package dev.neoplex.core.mixin;

import dev.neoplex.core.market.Vintage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A bottle keeps the length of a year from the day it was made. It follows vintageDays instead, so old and new bottles, their effects and the market all count alike. */
@Pseudo
@Mixin(targets = "net.satisfy.vinery.core.component.WineYearComponent", remap = false)
public abstract class WineYearMixin {
    @Inject(method = "daysPerYear", at = @At("RETURN"), cancellable = true, require = 0)
    private void neoplex$days(CallbackInfoReturnable<Integer> cir) { cir.setReturnValue(Vintage.wineDays(cir.getReturnValueI())); }

    /** Bottles loaded from before a change get the new length too, so they still stack with each other. */
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private static int neoplex$year(int days) { return Vintage.wineDays(days); }
}

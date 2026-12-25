package dev.neoplex.core.mixin.recruits;

import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets the noble's offers fill their list, however wide it is. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.NobleTradeScreen$TradeList")
public abstract class NobleTradeListMixin {
    @Inject(method = "getRowWidth", at = @At("HEAD"), cancellable = true)
    private void neoplex$width(CallbackInfoReturnable<Integer> ci) { ci.setReturnValue(neoplex$list().getWidth() - 14); }

    @Inject(method = "getRowLeft", at = @At("HEAD"), cancellable = true)
    private void neoplex$left(CallbackInfoReturnable<Integer> ci) { ci.setReturnValue(neoplex$list().getX() + 7); }

    @Inject(method = "getScrollbarPosition", at = @At("HEAD"), cancellable = true)
    private void neoplex$bar(CallbackInfoReturnable<Integer> ci) { ci.setReturnValue(neoplex$list().getX() + neoplex$list().getWidth() - 6); }

    private AbstractWidget neoplex$list() { return (AbstractWidget) (Object) this; }
}

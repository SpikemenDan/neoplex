package dev.neoplex.core.mixin;

import com.talhanation.recruits.client.ClientManager;
import com.talhanation.recruits.client.gui.NobleTradeScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The noble's hire screen counts the purse as well as coins in the inventory (the server charges it, see RecruitsNobleHireMixin). */
@Mixin(value = NobleTradeScreen.class, remap = false)
public abstract class RecruitsNobleScreenMixin {
    @Inject(method = "getPlayerCurrencyAmount", at = @At("RETURN"), cancellable = true, require = 0)
    private void neoplex$purse(CallbackInfoReturnable<Integer> cir) {
        int extra = dev.neoplex.core.client.NobleCurrencyMixinHelper.purseIn(ClientManager.currency);
        if (extra > 0) cir.setReturnValue((int) Math.min(Integer.MAX_VALUE, (long) cir.getReturnValue() + extra));
    }
}

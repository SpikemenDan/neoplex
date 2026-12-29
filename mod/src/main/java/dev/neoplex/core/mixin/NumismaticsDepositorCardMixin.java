package dev.neoplex.core.mixin;

import dev.ithundxr.createnumismatics.content.depositor.AbstractDepositorBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** A card inside a depositor no longer sends its coins to the bank: they wait in the depositor. */
@Mixin(value = AbstractDepositorBlockEntity.class, remap = false)
public abstract class NumismaticsDepositorCardMixin {
    @Inject(method = "getDepositAccount", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$noDeposit(CallbackInfoReturnable<UUID> cir) {
        if (dev.neoplex.core.compat.NumismaticsShopCardsOff.off()) cir.setReturnValue(null);
    }
}

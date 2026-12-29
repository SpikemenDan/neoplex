package dev.neoplex.core.mixin;

import dev.ithundxr.createnumismatics.content.backend.IDeductable;
import dev.ithundxr.createnumismatics.content.vendor.VendorBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** A card inside a shop no longer sends its takings to the bank or pays from it: the coins wait in the shop. */
@Mixin(value = VendorBlockEntity.class, remap = false)
public abstract class NumismaticsVendorCardMixin {
    @Inject(method = "getDepositAccount", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$noDeposit(CallbackInfoReturnable<UUID> cir) {
        if (dev.neoplex.core.compat.NumismaticsShopCardsOff.off()) cir.setReturnValue(null);
    }

    @Inject(method = "getDeductable", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$noPayout(CallbackInfoReturnable<IDeductable> cir) {
        if (dev.neoplex.core.compat.NumismaticsShopCardsOff.off()) cir.setReturnValue(null);
    }
}

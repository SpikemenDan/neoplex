package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.neoplex.core.compat.NumismaticsShopCardsOff;
import org.spongepowered.asm.mixin.Mixin;

/** The salepoint's card slot checks the card when it changes: that check may still read the card (see NumismaticsSalepointCardMixin). */
@Mixin(targets = "dev.ithundxr.createnumismatics.content.salepoint.SalepointPurchaseMenu$1", remap = false)
public abstract class NumismaticsSalepointMenuMixin {
    @WrapMethod(method = "setChanged", require = 1)
    private void neoplex$allowCard(Operation<Void> original) {
        boolean was = NumismaticsShopCardsOff.EXEMPT.get();
        NumismaticsShopCardsOff.EXEMPT.set(true);
        try { original.call(); }
        finally { NumismaticsShopCardsOff.EXEMPT.set(was); }
    }
}

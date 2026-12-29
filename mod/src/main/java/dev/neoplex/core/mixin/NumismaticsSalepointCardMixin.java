package dev.neoplex.core.mixin;

import dev.ithundxr.createnumismatics.content.backend.IAuthorizationCheckingDeductable;
import dev.ithundxr.createnumismatics.content.backend.IDeductable;
import dev.ithundxr.createnumismatics.content.backend.ReasonHolder;
import dev.ithundxr.createnumismatics.registry.packets.SalepointPurchasePacket;
import dev.neoplex.core.compat.NumismaticsShopCardsOff;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Salepoints only take bank cards, so they stay the one place a card can still pay (user's choice). */
@Mixin(value = SalepointPurchasePacket.class, remap = false)
public abstract class NumismaticsSalepointCardMixin {
    @Redirect(method = "handle", require = 1, at = @At(value = "INVOKE",
            target = "Ldev/ithundxr/createnumismatics/content/backend/IDeductable;getAuthorizationChecking(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Ldev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Ldev/ithundxr/createnumismatics/content/backend/IAuthorizationCheckingDeductable;"))
    private IAuthorizationCheckingDeductable neoplex$allowCard(ItemStack card, Player player, ReasonHolder reason) {
        NumismaticsShopCardsOff.EXEMPT.set(true);
        try { return IDeductable.getAuthorizationChecking(card, player, reason); }
        finally { NumismaticsShopCardsOff.EXEMPT.set(false); }
    }
}

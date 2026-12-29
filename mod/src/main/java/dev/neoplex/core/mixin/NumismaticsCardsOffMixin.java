package dev.neoplex.core.mixin;

import dev.ithundxr.createnumismatics.content.backend.IDeductable;
import dev.ithundxr.createnumismatics.content.backend.ReasonHolder;
import dev.ithundxr.createnumismatics.content.backend.behaviours.SliderStylePriceBehaviour;
import dev.ithundxr.createnumismatics.registry.NumismaticsTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Bank cards can't pay at shops: shops are paid in cash (purse and coins). */
@Mixin(value = SliderStylePriceBehaviour.class, remap = false)
public abstract class NumismaticsCardsOffMixin {
    @Redirect(method = "deduct(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;ZLdev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Z",
            require = 0, at = @At(value = "INVOKE",
            target = "Ldev/ithundxr/createnumismatics/content/backend/IDeductable;get(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Ldev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Ldev/ithundxr/createnumismatics/content/backend/IDeductable;"))
    private IDeductable neoplex$noCard(ItemStack stack, Player player, ReasonHolder reason) {
        if (dev.neoplex.core.compat.NumismaticsShopCardsOff.off() && dev.neoplex.core.compat.NumismaticsShopCardsOff.isCard(stack)) return null;
        return IDeductable.get(stack, player, reason);
    }
}

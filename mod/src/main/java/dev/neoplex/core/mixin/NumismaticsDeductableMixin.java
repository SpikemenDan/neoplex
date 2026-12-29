package dev.neoplex.core.mixin;

import com.mojang.datafixers.util.Either;
import dev.ithundxr.createnumismatics.content.backend.IDeductable;
import dev.ithundxr.createnumismatics.content.backend.ReasonHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** Bank cards don't pay for anything: every Numismatics payment by card (shops, depositors, stock tickers) goes through here. */
@Mixin(value = IDeductable.class, remap = false)
public interface NumismaticsDeductableMixin {
    @Inject(method = "getInternal(Lnet/minecraft/world/item/ItemStack;Lcom/mojang/datafixers/util/Either;Ldev/ithundxr/createnumismatics/content/backend/ReasonHolder;ZZ)Ldev/ithundxr/createnumismatics/content/backend/IDeductable;",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void neoplex$noCards(ItemStack stack, Either<Player, UUID> player, ReasonHolder reason, boolean mustBeAuthorized, boolean allowNullPlayers,
                                        CallbackInfoReturnable<IDeductable> cir) {
        if (dev.neoplex.core.compat.NumismaticsShopCardsOff.off() && dev.neoplex.core.compat.NumismaticsShopCardsOff.isCard(stack)
                && !dev.neoplex.core.compat.NumismaticsShopCardsOff.exempt()) cir.setReturnValue(null);
    }
}

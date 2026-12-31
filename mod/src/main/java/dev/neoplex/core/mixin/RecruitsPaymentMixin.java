package dev.neoplex.core.mixin;

import com.talhanation.recruits.FactionEvents;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Purse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Villager Recruits' payments (upkeep, claims) are paid by value from the purse and loose coins, not only in its one coin. */
@Mixin(value = FactionEvents.class, remap = false)
public abstract class RecruitsPaymentMixin {
    @Inject(method = "playerHasEnoughEmeralds", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$hasEnough(ServerPlayer player, int price, CallbackInfoReturnable<Boolean> cir) {
        long unit = dev.neoplex.core.compat.RecruitsCoins.unit();
        if (unit > 0) cir.setReturnValue(Economies.get().carried(player) >= unit * price);
    }

    @Inject(method = "doPayment", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$pay(Player player, int price, CallbackInfo ci) {
        long unit = dev.neoplex.core.compat.RecruitsCoins.unit();
        if (unit <= 0 || !(player instanceof ServerPlayer p)) return;
        dev.neoplex.core.economy.Statement.add(p.server, p.getUUID(), dev.neoplex.core.economy.Statement.Kind.RECRUITS, Economies.get().takeCarried(p, unit * price));
        ci.cancel();
    }
}

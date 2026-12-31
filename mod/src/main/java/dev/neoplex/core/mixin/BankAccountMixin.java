package dev.neoplex.core.mixin;

import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import dev.ithundxr.createnumismatics.content.backend.Coin;
import dev.ithundxr.createnumismatics.content.backend.ReasonHolder;
import dev.neoplex.core.bank.BalanceAccess;
import dev.neoplex.core.bank.CreditHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * Credit for Numismatics cards. Purchases (vendors, salepoints, depositors) go through the ReasonHolder
 * overloads of deduct and check getMaxWithdrawal first; both get the player's remaining credit added.
 * Taking coins out at a bank terminal uses a different path (setBalance), so it can never draw on credit.
 */
@Mixin(value = BankAccount.class, remap = false)
public abstract class BankAccountMixin implements BalanceAccess {
    @Shadow @Final public UUID id;
    @Shadow @Final public BankAccount.Type type;
    @Shadow private long additionalBalance;

    @Shadow public abstract int getBalance();
    @Shadow public abstract boolean deduct(int amount, boolean takeIfInsufficient);
    @Shadow public abstract boolean isClientSide();

    @Override
    public long neoplex$realBalance() {
        return (long) getBalance() + additionalBalance;
    }

    private boolean neoplex$isPlayerAccount() {
        return type == BankAccount.Type.PLAYER && !isClientSide();
    }

    @Inject(method = "getMaxWithdrawal", at = @At("RETURN"), cancellable = true)
    private void neoplex$addCredit(CallbackInfoReturnable<Integer> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (!neoplex$isPlayerAccount()) return;
        long withCredit = (long) cir.getReturnValueI() + CreditHooks.creditLeft(id);
        cir.setReturnValue((int) Math.min(Integer.MAX_VALUE, withCredit));
    }

    @Inject(method = "deduct(ILdev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Z", at = @At("HEAD"), cancellable = true)
    private void neoplex$deductOnCredit(int amount, ReasonHolder reason, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        neoplex$tryCredit(amount, cir);
    }

    @Inject(method = "deduct(Ldev/ithundxr/createnumismatics/content/backend/Coin;ILdev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Z", at = @At("HEAD"), cancellable = true)
    private void neoplex$deductCoinOnCredit(Coin coin, int count, ReasonHolder reason, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        neoplex$tryCredit(coin.toSpurs(count), cir);
    }

    /** Whoever changes a balance (this mod, a shop, a depositor, a command): a bank below zero is paid up first. */
    @Inject(method = "setBalance", at = @At("RETURN"))
    private void neoplex$settle(int balance, CallbackInfo ci) {
        if (dev.neoplex.core.Gate.on && neoplex$isPlayerAccount()) CreditHooks.changed(id);
    }

    /** What Numismatics itself pays in: a shop, depositor or salepoint with this player's card. */
    @Inject(method = "deposit(I)V", at = @At("RETURN"))
    private void neoplex$logDeposit(int amount, CallbackInfo ci) {
        if (dev.neoplex.core.Gate.on && neoplex$isPlayerAccount()) CreditHooks.paidIn(id, amount);
    }

    @Inject(method = "deduct(ILdev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Z", at = @At("RETURN"))
    private void neoplex$logCard(int amount, ReasonHolder reason, CallbackInfoReturnable<Boolean> cir) {
        if (dev.neoplex.core.Gate.on && neoplex$isPlayerAccount() && cir.getReturnValueZ()) CreditHooks.paidByCard(id, amount);
    }

    @Inject(method = "deduct(Ldev/ithundxr/createnumismatics/content/backend/Coin;ILdev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Z", at = @At("RETURN"))
    private void neoplex$logCardCoins(Coin coin, int count, ReasonHolder reason, CallbackInfoReturnable<Boolean> cir) {
        if (dev.neoplex.core.Gate.on && neoplex$isPlayerAccount() && cir.getReturnValueZ()) CreditHooks.paidByCard(id, coin.toSpurs(count));
    }

    /** Only steps in when the balance is short: empties the account and puts the rest on the owner's debt. */
    private void neoplex$tryCredit(int amount, CallbackInfoReturnable<Boolean> cir) {
        if (amount <= 0 || !neoplex$isPlayerAccount()) return;
        long real = neoplex$realBalance();
        if (real >= amount) return; // enough money: Numismatics handles it as normal
        long shortfall = amount - real;
        if (shortfall > CreditHooks.creditLeft(id)) return; // over the limit: Numismatics refuses as normal
        if (real > 0) deduct((int) real, false);
        CreditHooks.addCreditDebt(id, shortfall);
        cir.setReturnValue(true);
    }
}

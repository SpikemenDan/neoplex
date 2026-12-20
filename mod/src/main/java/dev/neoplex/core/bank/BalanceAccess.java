package dev.neoplex.core.bank;

/** Added to Numismatics' BankAccount by a mixin: the real money in the account, ignoring credit. */
public interface BalanceAccess {
    long neoplex$realBalance();
}

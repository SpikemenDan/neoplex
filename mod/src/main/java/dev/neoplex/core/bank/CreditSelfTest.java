package dev.neoplex.core.bank;

import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import dev.ithundxr.createnumismatics.content.backend.ReasonHolder;
import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * /ppadmin selftest credit: checks on a throwaway account that card credit still works with the installed
 * Numismatics version. Run it after updating Numismatics. Only loaded when Numismatics is installed.
 */
public final class CreditSelfTest {

    public static List<String> run(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        UUID id = UUID.randomUUID();
        PPData data = PPData.get(server);
        long limit = Config.CREDIT_LIMIT.get();
        BankAccount acc = Numismatics.BANK.getOrCreateAccount(id, BankAccount.Type.PLAYER);
        try {
            check(out, "mixin applied", acc instanceof BalanceAccess);
            acc.deposit(100);
            if (limit <= 0) { // no buying on credit (the default): cards spend only what's in the bank
                check(out, "card limit is the balance", acc.getMaxWithdrawal() == 100);
                check(out, "purchase of 150 with 100 refused", !acc.deduct(150, new ReasonHolder()) && data.player(id).debt == 0);
                check(out, "purchase of 60 with 100 goes through", acc.deduct(60, new ReasonHolder()) && acc.getBalance() == 40);
                check(out, "no debt from card purchases", data.player(id).debt == 0);
                acc.deposit(10);
                check(out, "coin withdrawals never go below 0", !acc.deduct(80, false));
                return out;
            }
            check(out, "card limit includes credit", acc.getMaxWithdrawal() == (int) Math.min(Integer.MAX_VALUE, 100 + limit));
            boolean paid = acc.deduct(150, new ReasonHolder());
            check(out, "purchase of 150 with 100 goes through", paid);
            check(out, "balance emptied", acc.getBalance() == 0);
            check(out, "50 became debt", data.player(id).debt == 50);
            boolean over = acc.deduct((int) Math.min(Integer.MAX_VALUE, limit), new ReasonHolder());
            check(out, "purchase over the credit limit refused", !over && data.player(id).debt == 50);
            acc.deposit(10);
            boolean cash = acc.deduct(20, false);
            check(out, "coin withdrawals never use credit", !cash);
        } catch (Throwable t) {
            out.add("FAIL exception: " + t);
        } finally {
            Numismatics.BANK.accounts.remove(id);
            Numismatics.BANK.markBankDirty();
            data.players.remove(id);
            data.setDirty();
        }
        return out;
    }

    private static void check(List<String> out, String name, boolean ok) {
        out.add((ok ? "PASS " : "FAIL ") + name);
    }

    private CreditSelfTest() {}
}

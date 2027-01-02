package dev.neoplex.core.bank;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Statement;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.UUID;

/** Called from the Numismatics mixin, so it must work with nothing but an account id. */
public final class CreditHooks {

    /** Credit still available: the limit minus current debt (death-penalty debt counts too). */
    public static long creditLeft(UUID player) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return 0;
        return 0; // no buying on credit: cards spend only what's in the bank (user 2026-12-23)
    }

    public static void addCreditDebt(UUID player, long amount) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || amount <= 0) return;
        PPData d = PPData.get(server);
        dev.neoplex.core.economy.Treasury.lend(server, player, amount);
        ServerPlayer p = server.getPlayerList().getPlayer(player);
        if (p != null) {
            p.sendSystemMessage(dev.neoplex.core.Theme.msg("Paid " + Economies.fmt(amount) + " on credit. Debt is now "
                    + Economies.fmt(d.player(player).debt) + ", credit left " + Economies.fmt(creditLeft(player)) + "."));
        }
    }

    private static MinecraftServer live() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null && Economies.ready() && server.isSameThread() ? server : null;
    }

    /** A balance changed. Quiet while the world loads. */
    public static void changed(UUID player) {
        MinecraftServer server = live();
        if (server != null) BankService.settle(server, player);
    }

    public static void paidIn(UUID player, long amount) {
        MinecraftServer server = live();
        if (server != null && !dev.neoplex.core.economy.NumismaticsEconomy.OURS) Statement.add(server, player, Statement.Kind.SHOP_SALE, amount);
    }

    public static void paidByCard(UUID player, long amount) {
        MinecraftServer server = live();
        if (server != null) Statement.add(server, player, Statement.Kind.SHOP, amount);
    }

    private CreditHooks() {}
}

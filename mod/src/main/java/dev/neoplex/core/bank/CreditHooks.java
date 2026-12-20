package dev.neoplex.core.bank;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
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
        long debt = PPData.get(server).player(player).debt;
        return Math.max(0, Config.CREDIT_LIMIT.get() - debt);
    }

    public static void addCreditDebt(UUID player, long amount) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || amount <= 0) return;
        PPData d = PPData.get(server);
        d.player(player).debt += amount;
        d.setDirty();
        ServerPlayer p = server.getPlayerList().getPlayer(player);
        if (p != null) {
            p.sendSystemMessage(Component.literal("Paid " + Economies.fmt(amount) + " on credit. Debt is now "
                    + Economies.fmt(d.player(player).debt) + ", credit left " + Economies.fmt(creditLeft(player)) + "."));
        }
    }

    private CreditHooks() {}
}

package dev.neoplex.core.economy;

import dev.neoplex.core.data.PPData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** Fallback with balances stored in the mod's own save data and no physical coins. */
public final class LedgerEconomy implements Economy {
    private final MinecraftServer server;

    public LedgerEconomy(MinecraftServer server) {
        this.server = server;
    }

    @Override public String name() { return "ledger"; }

    @Override
    public long bank(UUID player) {
        return PPData.get(server).player(player).ledgerBalance;
    }

    @Override
    public long withdrawBank(UUID player, long amount) {
        PPData d = PPData.get(server);
        var r = d.player(player);
        long taken = Math.min(Math.max(0, amount), r.ledgerBalance);
        r.ledgerBalance -= taken;
        d.setDirty();
        return taken;
    }

    @Override
    public long depositBank(UUID player, long amount) {
        long put = Math.max(0, amount);
        if (put == 0) return 0;
        PPData d = PPData.get(server);
        d.player(player).ledgerBalance += put;
        d.setDirty();
        dev.neoplex.core.bank.BankService.settle(server, player);
        return put;
    }

    @Override
    public long totalBanks(net.minecraft.server.MinecraftServer server) {
        long sum = 0;
        for (var r : PPData.get(server).players.values()) sum += r.ledgerBalance;
        return sum;
    }

    @Override public long carried(ServerPlayer player) { return Purse.value(player); }

    @Override public long takeCarried(ServerPlayer player, long amount) { long t = Purse.take(player, amount); if (t > 0) Purse.sync(player); return t; }
}

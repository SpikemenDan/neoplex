package dev.neoplex.core.bank;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.economy.Economies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/** Debt upkeep (interest, automatic repayment) and the bank-terminal rules. */
public final class BankService {
    public static final ResourceLocation TERMINAL_ID = ResourceLocation.parse("numismatics:bank_terminal");

    public static Block terminal() {
        Block b = BuiltInRegistries.BLOCK.get(TERMINAL_ID);
        return b == Blocks.AIR ? null : b;
    }

    /** True if coins can be deposited or withdrawn here. */
    public static boolean nearTerminal(ServerPlayer p) {
        int r = Config.TERMINAL_RANGE.get();
        if (r <= 0) return true;
        Block t = terminal();
        if (t == null) return true; // no Numismatics: nothing to stand near
        BlockPos c = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            if (p.level().getBlockState(pos).is(t)) return true;
        }
        return false;
    }

    /** Pays debt from the bank. Returns the amount repaid. */
    public static long repayFromBank(MinecraftServer server, UUID id, long max) {
        PPData d = PPData.get(server);
        PlayerRecord r = d.player(id);
        long want = Math.min(max, r.debt);
        if (want <= 0) return 0;
        long paid = Economies.get().withdrawBank(id, want);
        if (paid > 0) {
            r.debt -= paid;
            dev.neoplex.core.economy.Treasury.receive(server, dev.neoplex.core.economy.Treasury.DEBT_REPAID, paid);
            dev.neoplex.core.economy.Treasury.vanishRepaid(server, r, paid);
            d.setDirty();
        }
        return paid;
    }

    /** Called once a minute. */
    public static void tick(MinecraftServer server) {
        PPData d = PPData.get(server);
        long today = LocalDate.now().toEpochDay();
        if (d.lastInterestDay < 0) d.lastInterestDay = today;
        double rate = Config.INTEREST_PERCENT_PER_DAY.get() / 100.0;
        boolean newDay = today > d.lastInterestDay;
        for (Map.Entry<UUID, PlayerRecord> e : d.players.entrySet()) {
            PlayerRecord r = e.getValue();
            if (r.debt <= 0) continue;
            if (newDay && rate > 0) {
                long days = today - d.lastInterestDay;
                long before = r.debt;
                for (long i = 0; i < days; i++) r.debt += (long) Math.ceil(r.debt * rate);
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p != null) p.sendSystemMessage(dev.neoplex.core.Theme.msg("Interest of " + Economies.fmt(r.debt - before) + " was added to your debt."));
            }
            if (Config.AUTO_REPAY_FROM_BANK.get()) {
                long keep = r.status == dev.neoplex.core.data.Status.PROTECTED ? dev.neoplex.core.rules.ProtectionFee.reserve() : 0; // leave the next protection fee
                long paid = repayFromBank(server, e.getKey(), Math.min(r.debt, Math.max(0, Economies.get().bank(e.getKey()) - keep)));
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (paid > 0 && p != null) {
                    p.sendSystemMessage(dev.neoplex.core.Theme.msg(Economies.fmt(paid) + " from your bank paid off debt. Debt left: " + Economies.fmt(r.debt) + "."));
                }
            }
        }
        if (newDay) {
            d.lastInterestDay = today;
            d.setDirty();
        }
    }

    private BankService() {}
}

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

import java.util.Map;
import java.util.UUID;

/** A bank is one number that can go below zero (PlayerRecord.debt holds that part), and the bank-terminal rules. */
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

    /** The one number a player sees as their bank: below zero while they owe the government. */
    public static long balance(MinecraftServer server, UUID id) {
        return Economies.get().bank(id) - owed(server, id);
    }

    /** How far below zero a bank is, or 0. */
    public static long owed(MinecraftServer server, UUID id) {
        PlayerRecord r = PPData.get(server).players.get(id);
        return r == null ? 0 : r.debt;
    }

    public static boolean below(MinecraftServer server, UUID id) { return owed(server, id) > 0; }

    /** Why something is closed to a player whose bank is below zero, or null if it isn't. what: "buy land". */
    public static String refuse(MinecraftServer server, UUID id, String what) {
        long owed = owed(server, id);
        return owed <= 0 ? null : "Your bank is at " + Economies.fmt(-owed) + ". Bring it back to 0 to " + what + ".";
    }

    /** What the last settle of each bank put toward its debt, for the money log's line about where that money came from. */
    private static final Map<UUID, Long> SETTLED = new java.util.HashMap<>();

    public static long takeSettled(UUID id) { Long n = SETTLED.remove(id); return n == null ? 0 : n; }

    /**
     * Money that reaches a bank below zero pays that off first, so a bank never holds money and owes some at once.
     * Runs whenever a balance changes, whoever changed it.
     */
    public static void settle(MinecraftServer server, UUID id) {
        PPData d = PPData.get(server);
        PlayerRecord r = d.players.get(id);
        if (r == null || r.debt <= 0) return;
        long n = Math.min(r.debt, Economies.get().bank(id));
        if (n <= 0) return;
        r.debt -= n; // first: taking the money out changes the balance, which runs this again
        long paid = Economies.get().withdrawBank(id, n);
        r.debt += n - paid;
        dev.neoplex.core.economy.Treasury.receive(server, dev.neoplex.core.economy.Treasury.DEBT_REPAID, paid);
        dev.neoplex.core.economy.Treasury.vanishRepaid(server, r, paid);
        SETTLED.merge(id, paid, Long::sum);
        d.setDirty();
    }

    /**
     * When the rules start in a world. Before 0.29 a bank could hold a day's insurance beside a debt: the two become one
     * number, and those players get the pass a death gives, so nobody loses their insurance to the change itself.
     */
    public static void start(MinecraftServer server) {
        for (Map.Entry<UUID, PlayerRecord> e : PPData.get(server).players.entrySet()) {
            if (e.getValue().debt <= 0 || Economies.get().bank(e.getKey()) <= 0) continue;
            settle(server, e.getKey());
            takeSettled(e.getKey());
            e.getValue().diedSinceFee = true;
        }
    }

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() { SETTLED.clear(); }

    private BankService() {}
}

package dev.neoplex.core.hud;

import dev.neoplex.core.data.PPData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * Keeps a real scoreboard objective, "networth", with every player's bank balance (cash isn't counted). It isn't
 * shown anywhere by itself: point a Create Display Link at a command block, pick "Scoreboard" and the objective
 * networth, and a Display Board shows the leaderboard.
 */
public final class NetWorthBoard {
    public static final String OBJECTIVE = "networth";

    public static void tick(MinecraftServer server) {
        Scoreboard sb = server.getScoreboard();
        Objective o = sb.getObjective(OBJECTIVE);
        if (o == null) o = sb.addObjective(OBJECTIVE, ObjectiveCriteria.DUMMY, Component.literal("Net worth"),
                ObjectiveCriteria.RenderType.INTEGER, false, null);
        for (var e : PPData.get(server).players.entrySet()) {
            String name = e.getValue().lastName;
            if (name == null || name.isEmpty()) continue;
            long bank = dev.neoplex.core.bank.BankService.balance(server, e.getKey());
            sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly(name), o).set((int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, bank)));
        }
    }

    private NetWorthBoard() {}
}

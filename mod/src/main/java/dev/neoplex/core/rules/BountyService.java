package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.opac.Opac;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One bounty per real day on a random online player. Nobody is picked twice until everyone online has been.
 * The target must survive a set amount of online time (the timer pauses while they are offline).
 * A kill by a non-teammate pays the killer; surviving pays the target. Rewards are minted by the government.
 */
public final class BountyService {

    /** Called once a second. */
    public static void tick(MinecraftServer server) {
        if (!Config.BOUNTY_ENABLED.get()) return;
        PPData d = PPData.get(server);
        if (d.extra.getLong("bountyPausedUntil") > System.currentTimeMillis()) return; // paused: no new bounty, the running timer waits
        if (d.bountyTarget == null) {
            long today = LocalDate.now().toEpochDay();
            int startedToday = d.extra.getLong("bountyDay") == today ? d.extra.getInt("bountiesToday") : 0;
            if (startedToday < Config.BOUNTIES_PER_DAY.get() && server.getPlayerCount() >= Config.BOUNTY_MIN_ONLINE.get()) {
                start(server, null);
            }
            return;
        }
        ServerPlayer target = server.getPlayerList().getPlayer(d.bountyTarget);
        if (target == null || target.isSpectator()) return; // paused while offline or waiting to log in (offline-mode login screen)
        if (ZoneService.inSafeZone(target)) return; // only time spent in a Rogue Zone counts
        d.bountyTicksLeft -= 20;
        d.setDirty();
        if (d.bountyTicksLeft <= 0) {
            long reward = Config.BOUNTY_SURVIVAL_REWARD.get();
            dev.neoplex.core.economy.Treasury.create(server, dev.neoplex.core.economy.Treasury.BOUNTY, target.getUUID(), reward); // the Mainland nobles pay: new money
            broadcast(server, target.getGameProfile().getName() + " survived the bounty and earns " + Economies.fmt(reward) + ".");
            d.bountyTarget = null;
        }
    }

    /** The Sheriff (or an admin) pauses the daily bounty for a while, up to bountyPauseMaxHours. 0 resumes it. */
    public static String pause(MinecraftServer server, int hours, String who) {
        PPData d = PPData.get(server);
        if (hours <= 0) {
            d.extra.remove("bountyPausedUntil");
            d.setDirty();
            broadcast(server, "The daily bounty is back on (" + who + ").");
            return "The daily bounty is running again.";
        }
        int max = Config.BOUNTY_PAUSE_MAX_HOURS.get();
        if (hours > max) return "The bounty can be paused for at most " + max + " hours at a time.";
        d.extra.putLong("bountyPausedUntil", System.currentTimeMillis() + hours * 3_600_000L);
        d.setDirty();
        broadcast(server, "The daily bounty is paused for " + hours + " hour(s) (" + who + ").");
        dev.neoplex.core.market.Warehouse.log(server, "[gov] " + who + " paused the bounty for " + hours + "h");
        return "Bounty paused for " + hours + " hour(s). It starts again by itself.";
    }

    /** Starts a bounty now. A null target means pick at random. Returns the target, or null if nobody qualifies. */
    public static ServerPlayer start(MinecraftServer server, ServerPlayer forced) {
        PPData d = PPData.get(server);
        ServerPlayer target = forced;
        if (target == null) {
            List<ServerPlayer> pool = new ArrayList<>();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!p.isSpectator() && !p.isCreative() && !d.bountyPastTargets.contains(p.getUUID())) pool.add(p);
            }
            if (pool.isEmpty()) { // everyone online has had a turn: start a new round
                d.bountyPastTargets.clear();
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (!p.isSpectator() && !p.isCreative()) pool.add(p);
                }
            }
            if (pool.isEmpty()) return null;
            target = pool.get(server.overworld().getRandom().nextInt(pool.size()));
        }
        d.bountyTarget = target.getUUID();
        d.bountyTicksLeft = Config.BOUNTY_SURVIVE_MINUTES.get() * 1200;
        long day = LocalDate.now().toEpochDay();
        if (d.extra.getLong("bountyDay") != day) { d.extra.putLong("bountyDay", day); d.extra.putInt("bountiesToday", 0); }
        d.extra.putInt("bountiesToday", d.extra.getInt("bountiesToday") + 1);
        d.bountyLastStartDay = day;
        d.bountyPastTargets.add(target.getUUID());
        d.setDirty();
        broadcast(server, "Daily bounty: " + target.getGameProfile().getName() + ". Kill them within "
                + Config.BOUNTY_SURVIVE_MINUTES.get() + " minutes of their playtime for " + Economies.fmt(Config.BOUNTY_KILL_REWARD.get()) + ".");
        return target;
    }

    /** Called on every player death. killer may be null. */
    public static void onDeath(MinecraftServer server, ServerPlayer victim, UUID killer) {
        PPData d = PPData.get(server);
        if (!victim.getUUID().equals(d.bountyTarget) || killer == null) return;
        if (Opac.sameParty(server, killer, victim.getUUID())) return; // teammates can't claim; bounty stays up
        long reward = Config.BOUNTY_KILL_REWARD.get();
        dev.neoplex.core.economy.Treasury.create(server, dev.neoplex.core.economy.Treasury.BOUNTY, killer, reward);
        ServerPlayer k = server.getPlayerList().getPlayer(killer);
        String name = k != null ? k.getGameProfile().getName() : "Someone";
        broadcast(server, name + " claimed the bounty on " + victim.getGameProfile().getName() + " for " + Economies.fmt(reward) + ".");
        d.bountyTarget = null;
        d.setDirty();
    }

    public static Component describe(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (d.bountyTarget == null) return Component.literal("No bounty right now.");
        ServerPlayer t = server.getPlayerList().getPlayer(d.bountyTarget);
        String name = t != null ? t.getGameProfile().getName() : d.player(d.bountyTarget).lastName + " (offline, timer paused)";
        int mins = Math.max(0, d.bountyTicksLeft / 1200);
        return Component.literal("Bounty on " + name + ": " + Economies.fmt(Config.BOUNTY_KILL_REWARD.get()) + ", about " + mins + " minutes of their playtime left.");
    }

    public static void clear(MinecraftServer server) {
        PPData d = PPData.get(server);
        d.bountyTarget = null;
        d.setDirty();
    }

    private static void broadcast(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text).withStyle(dev.neoplex.core.Theme.ACCENT), false);
    }

    private BountyService() {}
}

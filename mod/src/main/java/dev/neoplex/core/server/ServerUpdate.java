package dev.neoplex.core.server;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.Theme;
import dev.neoplex.core.rules.UpdateCountdown;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Coordinates in-game {@code /update} with {@code Neoplex Server}.
 * Writes {@link #MARKER} in the server directory and halts cleanly so the host app pulls the latest pack and restarts.
 */
public final class ServerUpdate {
    /** Marker file watched by Neoplex Server on clean exit to trigger Prepare() + restart. */
    public static final String MARKER = ".neoplex-update-restart";

    private static final UpdateCountdown COUNTDOWN = new UpdateCountdown();

    public static boolean isActive() { return COUNTDOWN.active(); }
    public static int remaining() { return COUNTDOWN.remaining(); }
    public static String scheduledBy() { return COUNTDOWN.scheduledBy(); }

    public static int start(CommandSourceStack src, int seconds) {
        MinecraftServer server = src.getServer();
        if (!server.isDedicatedServer()) {
            src.sendFailure(Component.literal("Only dedicated servers managed by Neoplex Server support /update."));
            return 0;
        }
        String who = src.getTextName();
        int sec = COUNTDOWN.schedule(seconds, who);
        if (sec == 0) {
            COUNTDOWN.cancel();
            execute(server, who);
            return 1;
        }
        String span = UpdateCountdown.formatSeconds(sec);
        broadcast(server, "Server will restart in " + span + " to install a Neoplex update.");
        NeoplexCore.LOGGER.info("Server update restart scheduled in {}s by {}", sec, who);
        return 1;
    }

    public static int cancel(CommandSourceStack src) {
        MinecraftServer server = src.getServer();
        boolean had = COUNTDOWN.cancel();
        try { Files.deleteIfExists(marker(server)); } catch (IOException ignored) {}
        if (!had) {
            src.sendSuccess(() -> Theme.msg("No update restart is scheduled."), false);
            return 0;
        }
        broadcast(server, "Scheduled server update restart was cancelled.");
        NeoplexCore.LOGGER.info("Server update restart cancelled by {}", src.getTextName());
        return 1;
    }

    public static int status(CommandSourceStack src) {
        if (!COUNTDOWN.active()) {
            src.sendSuccess(() -> Theme.msg("No update restart is scheduled. Run /update [seconds|now] to restart and apply updates."), false);
            return 1;
        }
        String span = UpdateCountdown.formatSeconds(COUNTDOWN.remaining());
        String by = COUNTDOWN.scheduledBy();
        src.sendSuccess(() -> Theme.msg("Update restart scheduled in " + span + (by.isEmpty() ? "" : " (by " + by + ")") + ". Use /update cancel to abort."), false);
        return 1;
    }

    /** Called once per second from {@code Events.onServerTick}. */
    public static void tick(MinecraftServer server) {
        if (!COUNTDOWN.active()) return;
        String who = COUNTDOWN.scheduledBy();
        UpdateCountdown.Tick t = COUNTDOWN.tick();
        if (t.action() == UpdateCountdown.Action.WARN) {
            broadcast(server, "Server restarting for a Neoplex update in " + UpdateCountdown.formatSeconds(t.remaining()) + "...");
        } else if (t.action() == UpdateCountdown.Action.EXECUTE) {
            execute(server, who);
        }
    }

    private static void execute(MinecraftServer server, String who) {
        try {
            Files.writeString(marker(server), "requestedBy=" + (who == null ? "" : who) + "\n");
        } catch (IOException e) {
            NeoplexCore.LOGGER.error("Failed to write {} marker: {}", MARKER, e.toString());
            broadcast(server, "Couldn't write update restart marker; restart aborted.");
            return;
        }
        broadcast(server, "Server is restarting now to install a Neoplex update...");
        NeoplexCore.LOGGER.info("Stopping server cleanly for Neoplex Server update restart (requested by {})", who);
        server.halt(false);
    }

    private static Path marker(MinecraftServer server) {
        return server.getServerDirectory().resolve(MARKER);
    }

    private static void broadcast(MinecraftServer server, String text) {
        Component msg = Theme.msg(text);
        server.getPlayerList().broadcastSystemMessage(msg, false);
        for (var p : server.getPlayerList().getPlayers()) {
            p.displayClientMessage(Component.literal(text), true);
        }
    }

    public static void resetForNewWorld() { COUNTDOWN.cancel(); }

    private ServerUpdate() {}
}

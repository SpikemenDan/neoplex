package dev.neoplex.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;

import java.nio.file.Files;
import java.nio.file.Path;

import static net.minecraft.commands.Commands.literal;

/**
 * Whether Neoplex Core's rules run. A dedicated server always runs them. A single-player, LAN or
 * Essential world (the game's built-in server) runs them only after its host turns them on with
 * /neoplex on, which leaves a marker file in that world's folder. On a player's own game Core
 * otherwise does nothing, so joining the real server is unchanged.
 */
public final class Gate {
    public static volatile boolean on;
    private static boolean eventsRegistered;

    private static final String MARKER = "neoplexcore-enabled";

    private static Path marker(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(MARKER);
    }

    /** Test hook: -Dneoplexcore.testBuiltIn=true makes a dedicated server behave like a single-player world's. */
    static boolean dedicated(MinecraftServer server) {
        return server.isDedicatedServer() && !Boolean.getBoolean("neoplexcore.testBuiltIn");
    }

    public static boolean wanted(MinecraftServer server) {
        return dedicated(server) || Files.exists(marker(server));
    }

    /** Called before the world loads its data. */
    static void aboutToStart(MinecraftServer server) {
        on = wanted(server);
        if (on) registerEvents();
    }

    /** Called once the server is running: the one-time setup that needs the world. */
    static void started(MinecraftServer server) {
        if (on) NeoplexCore.setUp(server);
    }

    static void stopped() {
        on = false;
        unregisterEvents();
    }

    private static synchronized void registerEvents() {
        if (eventsRegistered) return;
        NeoForge.EVENT_BUS.register(Events.class);
        eventsRegistered = true;
    }

    private static synchronized void unregisterEvents() {
        if (!eventsRegistered) return;
        NeoForge.EVENT_BUS.unregister(Events.class);
        eventsRegistered = false;
    }

    /** Moves every command built in {@code built} into {@code target}, visible only while Core is on. */
    static void gateAll(CommandDispatcher<CommandSourceStack> built, CommandDispatcher<CommandSourceStack> target) {
        for (CommandNode<CommandSourceStack> child : built.getRoot().getChildren()) {
            if (!(child instanceof LiteralCommandNode<CommandSourceStack> lit)) continue;
            var req = lit.getRequirement();
            LiteralArgumentBuilder<CommandSourceStack> b = literal(lit.getLiteral()).requires(s -> on && req.test(s));
            if (lit.getCommand() != null) b.executes(lit.getCommand());
            for (CommandNode<CommandSourceStack> c : lit.getChildren()) b.then(c);
            target.register(b);
        }
    }

    private static boolean host(CommandSourceStack s) {
        MinecraftServer server = s.getServer();
        if (dedicated(server)) return false;
        if (s.hasPermission(2)) return true;
        var p = s.getPlayer();
        return p != null && server.isSingleplayerOwner(p.getGameProfile());
    }

    /** /neoplex on|off|status, for the host of a single-player, LAN or Essential world. */
    static void registerHostCommand(CommandDispatcher<CommandSourceStack> d) {
        d.register(literal("neoplex").requires(Gate::host)
                .executes(c -> status(c.getSource()))
                .then(literal("status").executes(c -> status(c.getSource())))
                .then(literal("on").executes(c -> set(c.getSource(), true)))
                .then(literal("off").executes(c -> set(c.getSource(), false))));
    }

    private static int status(CommandSourceStack s) {
        boolean marked = Files.exists(marker(s.getServer()));
        s.sendSuccess(() -> Theme.msg(on && !marked
                ? "Neoplex rules are on until this world is closed, then they turn off. /neoplex on keeps them."
                : on ? "Neoplex rules are on in this world. /neoplex off turns them off."
                : "Neoplex rules are off in this world. /neoplex on turns on insurance, land prices, the government and the rest of the server's rules here."), false);
        return 1;
    }

    private static int set(CommandSourceStack s, boolean want) {
        MinecraftServer server = s.getServer();
        if (want == Files.exists(marker(server))) return status(s);
        try {
            if (want) Files.writeString(marker(server), "Neoplex Core rules are on in this world. Delete this file, or run /neoplex off, to turn them off.\n");
            else Files.deleteIfExists(marker(server));
        } catch (java.io.IOException e) {
            s.sendFailure(Component.literal("Couldn't save the setting: " + e.getMessage()));
            return 0;
        }
        NeoplexCore.LOGGER.info("Neoplex Core turned {} in this world by {}", want ? "on" : "off", s.getTextName());
        if (!want) {
            // Turning off takes effect when the world is next opened, so nothing is left half done
            // (open trades, kept items, forced chunks, removed recipes).
            s.sendSuccess(() -> Theme.msg("Neoplex rules turn off when this world is next opened. /neoplex on before then keeps them."), false);
            return 1;
        }
        if (!on) {
            on = true;
            registerEvents();
            NeoplexCore.setUp(server);
            NeoplexCore.migrate(server);
            for (var p : server.getPlayerList().getPlayers()) Events.joined(p);
        }
        for (var p : server.getPlayerList().getPlayers()) server.getCommands().sendCommands(p);
        server.getPlayerList().broadcastSystemMessage(Theme.msg("Neoplex rules are now on in this world. Type /pp to see your status."), false);
        return 1;
    }
}

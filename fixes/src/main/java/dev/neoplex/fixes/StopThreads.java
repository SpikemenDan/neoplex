package dev.neoplex.fixes;

import java.lang.reflect.Field;
import java.util.Timer;
import java.util.concurrent.ExecutorService;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Two mods leave a thread running after the server stops, so "stop" saved the world but Java never closed:
 * - Discord Integration's Timer, which the mod only stops when its bot started (blank settings or a wrong token).
 * - Villager Recruits' DelayedExecutor, started the first time a player leaves and never shut down.
 * After the server has stopped, stop both. Recruits only on a dedicated server: in single-player the next world
 * needs it again, and the game exits by itself there.
 */
public final class StopThreads {
    private StopThreads() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void stopped(ServerStoppedEvent event) {
        if (ModList.get().isLoaded("dcintegration")
                && field("de.erdbeerbaerlp.dcintegration.common.DiscordIntegration", "timer") instanceof Timer timer) {
            timer.cancel();
        }
        if (event.getServer().isDedicatedServer() && ModList.get().isLoaded("recruits")
                && field("com.talhanation.recruits.util.DelayedExecutor", "scheduler") instanceof ExecutorService pool) {
            pool.shutdownNow();
        }
    }

    private static Object field(String owner, String name) {
        try {
            Field f = Class.forName(owner).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null; // another version of the mod: leave it alone
        }
    }
}

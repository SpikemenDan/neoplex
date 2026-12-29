package dev.neoplex.fixes;

import java.lang.reflect.Field;
import java.util.Timer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Discord Integration keeps a Timer thread that it only stops when its bot started. With no bot set up yet
 * (blank settings or a wrong token), that thread kept Java running after "stop", so the server never closed.
 * After the server has stopped, cancel that timer; with a working bot the mod has already done the same.
 */
public final class DiscordStop {
    private DiscordStop() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void stopped(ServerStoppedEvent event) {
        if (!ModList.get().isLoaded("dcintegration")) return;
        try {
            Field f = Class.forName("de.erdbeerbaerlp.dcintegration.common.DiscordIntegration").getDeclaredField("timer");
            f.setAccessible(true);
            if (f.get(null) instanceof Timer timer) timer.cancel();
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Another version of the mod: leave it alone.
        }
    }
}

package dev.plunderprotect;

import com.mojang.logging.LogUtils;
import dev.plunderprotect.economy.Economies;
import dev.plunderprotect.land.ClaimListener;
import dev.plunderprotect.land.LandRules;
import dev.plunderprotect.opac.Opac;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

/**
 * Plunder & Protect server rules. Server-side only: no items, blocks, packets or client code,
 * so a fix is one jar swap on the host and players never reinstall anything.
 */
@Mod(PlunderProtect.MOD_ID)
public final class PlunderProtect {
    public static final String MOD_ID = "plunderprotect";
    public static final Logger LOGGER = LogUtils.getLogger();

    public PlunderProtect(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        NeoForge.EVENT_BUS.register(Events.class);
        NeoForge.EVENT_BUS.register(Commands.class);
        NeoForge.EVENT_BUS.addListener(PlunderProtect::onServerStarted);
        NeoForge.EVENT_BUS.addListener(PlunderProtect::onServerStopped);
    }

    private static void onServerStarted(ServerStartedEvent e) {
        Economies.init(e.getServer());
        Opac.api(e.getServer()).getServerClaimsManager().getActionListenerManager().register(new ClaimListener());
        LOGGER.info("Plunder & Protect rules loaded");
    }

    private static void onServerStopped(ServerStoppedEvent e) {
        LandRules.clearCache();
    }
}

package dev.neoplex.core;

import com.mojang.logging.LogUtils;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.land.ClaimListener;
import dev.neoplex.core.land.LandRules;
import dev.neoplex.core.opac.Opac;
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
@Mod(NeoplexCore.MOD_ID)
public final class NeoplexCore {
    public static final String MOD_ID = "neoplexcore";
    public static final Logger LOGGER = LogUtils.getLogger();

    public NeoplexCore(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        NeoForge.EVENT_BUS.register(Events.class);
        NeoForge.EVENT_BUS.register(Commands.class);
        CuriosCompat.register();
        HandmadeFood.register(modBus);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, FoodTrades::onVillagerTrades);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, FoodTrades::onWandererTrades);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, FoodTrades::onInteract);
        NeoForge.EVENT_BUS.addListener(NeoplexCore::onServerStarted);
        NeoForge.EVENT_BUS.addListener(NeoplexCore::onServerStopped);
    }

    private static void onServerStarted(ServerStartedEvent e) {
        Economies.init(e.getServer());
        HandmadeFood.reload();
        DisabledItems.reload();
        dev.neoplex.core.market.BaseValues.compute(e.getServer());
        dev.neoplex.core.economy.Treasury.init(e.getServer());
        dev.neoplex.core.bank.AtmService.removeRecipes(e.getServer());
        dev.neoplex.core.market.Warehouse.forceLoadAll(e.getServer());
        Opac.api(e.getServer()).getServerClaimsManager().getActionListenerManager().register(new ClaimListener());
        LOGGER.info("Neoplex Core loaded");
    }

    private static void onServerStopped(ServerStoppedEvent e) {
        LandRules.clearCache();
    }
}

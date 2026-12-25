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
 * Neoplex rules. The rules run on the server (or a world where the host turned them on); the only
 * client part is the status display, and players without this mod can still join.
 */
@Mod(NeoplexCore.MOD_ID)
public final class NeoplexCore {
    public static final String MOD_ID = "neoplexcore";
    public static final Logger LOGGER = LogUtils.getLogger();

    public NeoplexCore(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, dev.neoplex.core.client.ClientConfig.SPEC);
        modBus.addListener(dev.neoplex.core.net.Network::register);
        NeoForge.EVENT_BUS.register(Commands.class);
        CuriosCompat.register();
        dev.neoplex.core.quest.QuestMoney.init();
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, FoodTrades::onVillagerTrades);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, FoodTrades::onInteract);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> Gate.aboutToStart(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> Gate.started(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> emeraldsOut(e.getServer()));
        NeoForge.EVENT_BUS.addListener(NeoplexCore::onServerStopped);
    }

    private static boolean claimListenerAdded;

    /** One-time setup for a world where the rules are on (see {@link Gate}). */
    static void setUp(net.minecraft.server.MinecraftServer server) {
        Economies.init(server);
        dev.neoplex.core.market.BaseValues.compute(server);
        dev.neoplex.core.economy.Treasury.init(server);
        dev.neoplex.core.bank.AtmService.removeRecipes(server);
        dev.neoplex.core.market.Warehouse.forceLoadAll(server);
        if (!claimListenerAdded) {
            Opac.api(server).getServerClaimsManager().getActionListenerManager().register(new ClaimListener());
            claimListenerAdded = true;
        }
        LOGGER.info("Neoplex Core loaded");
    }

    private static void onServerStopped(ServerStoppedEvent e) {
        LandRules.clearCache();
        claimListenerAdded = false;
        Gate.stopped();
        // One game run can open several worlds: forget everything this one held in memory.
        dev.neoplex.core.land.LandNames.resetForNewWorld();
        dev.neoplex.core.rules.ZoneService.resetForNewWorld();
        Events.resetForNewWorld();
        dev.neoplex.core.hud.BalanceSidebar.resetForNewWorld();
        dev.neoplex.core.gov.Government.resetForNewWorld();
        dev.neoplex.core.bank.AtmService.resetForNewWorld();
        dev.neoplex.core.rules.CombatTracker.resetForNewWorld();
        dev.neoplex.core.market.Warehouse.resetForNewWorld();
        dev.neoplex.core.gov.Law.resetForNewWorld();
        dev.neoplex.core.trade.TradeManager.resetForNewWorld();
        dev.neoplex.core.market.Vintage.resetForNewWorld();
        dev.neoplex.core.gov.Role.resetForNewWorld();
        Perf.reset();
    }

    /** Once per world: emeralds leave the government market's list (villagers and loot hand them out freely). */
    static void emeraldsOut(net.minecraft.server.MinecraftServer server) {
        var d = dev.neoplex.core.data.PPData.get(server);
        if (d.extra.getBoolean("emeraldsOut")) return;
        d.extra.putBoolean("emeraldsOut", true);
        d.setDirty();
        var list = new java.util.ArrayList<String>(Config.RAW_GOODS.get());
        if (list.remove("minecraft:emerald")) {
            Config.RAW_GOODS.set(list);
            LOGGER.info("Removed minecraft:emerald from rawGoods");
        }
    }

}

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
        modBus.addListener(NeoplexCore::onModifyComponents);
        NeoForge.EVENT_BUS.register(Commands.class);
        NeoForge.EVENT_BUS.register(dev.neoplex.core.land.OutskirtsEvents.class);
        NeoForge.EVENT_BUS.register(dev.neoplex.core.building.StorageMarker.class);
        CuriosCompat.register();
        CarryOnCompat.register();
        dev.neoplex.core.quest.QuestMoney.init();
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, FoodTrades::onVillagerTrades);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, dev.neoplex.core.ambush.ShipBounties::onVillagerTrades);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, FoodTrades::onInteract);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> Gate.aboutToStart(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> Gate.started(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> { if (Gate.on) migrate(e.getServer()); });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> { if (Gate.on) dev.neoplex.core.quest.QuestHarvest.tick(e.getServer()); }); // before the last save
        NeoForge.EVENT_BUS.addListener(NeoplexCore::onServerStopped);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, dev.neoplex.core.land.TeamChat::onCommand);
        // With the rules turned off, a purse can't be used: its coins go back into the inventory (or at the player's feet)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            if (Gate.on || !(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)) return;
            var r = dev.neoplex.core.data.PPData.get(p.getServer()).players.get(p.getUUID());
            if (r == null || r.purse.isEmpty()) return;
            for (var st : dev.neoplex.core.economy.Purse.empty(p)) if (!p.getInventory().add(st)) p.drop(st, false);
        });
    }

    private static boolean claimListenerAdded;

    /** One-time setup for a world where the rules are on (see {@link Gate}). */
    static void setUp(net.minecraft.server.MinecraftServer server) {
        Economies.init(server);
        dev.neoplex.core.bank.BankService.start(server);
        dev.neoplex.core.market.BaseValues.compute(server);
        dev.neoplex.core.economy.Treasury.init(server);
        dev.neoplex.core.bank.AtmService.removeRecipes(server);
        dev.neoplex.core.market.Warehouse.forceLoadAll(server);
        if (!claimListenerAdded) {
            Opac.api(server).getServerClaimsManager().getActionListenerManager().register(new ClaimListener());
            Opac.api(server).getServerClaimsManager().getChunkAccessOverriderManager().register(new dev.neoplex.core.opac.BlockedFromLand());
            claimListenerAdded = true;
        }
        LOGGER.info("Neoplex Core loaded");
    }

    /** Whole cakes and leche flan stack to 64 so every food trades whole on the farmer's market. */
    private static void onModifyComponents(net.neoforged.neoforge.event.ModifyDefaultComponentsEvent e) {
        for (String id : new String[] {"minecraft:cake", "ubesdelight:ube_cake", "ubesdelight:leche_flan_feast"}) {
            var opt = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse(id));
            opt.ifPresent(item -> e.modify(item, b -> b.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 64)));
        }
    }

    private static void onServerStopped(ServerStoppedEvent e) {
        LandRules.clearCache();
        claimListenerAdded = false;
        Gate.stopped();
        // One game run can open several worlds: forget everything this one held in memory.
        dev.neoplex.core.land.LandNames.resetForNewWorld();
        dev.neoplex.core.land.Lands.resetForNewWorld();
        dev.neoplex.core.land.TeamChat.resetForNewWorld();
        dev.neoplex.core.rules.ZoneService.resetForNewWorld();
        Events.resetForNewWorld();
        Economies.resetForNewWorld();
        dev.neoplex.core.bank.BankService.resetForNewWorld();
        dev.neoplex.core.hud.BalanceSidebar.resetForNewWorld();
        dev.neoplex.core.gov.Government.resetForNewWorld();
        dev.neoplex.core.bank.AtmService.resetForNewWorld();
        dev.neoplex.core.rules.CombatTracker.resetForNewWorld();
        dev.neoplex.core.rules.HoeArea.resetForNewWorld();
        dev.neoplex.core.quest.QuestHarvest.resetForNewWorld();
        dev.neoplex.core.market.Warehouse.resetForNewWorld();
        dev.neoplex.core.market.MarketList.resetForNewWorld();
        dev.neoplex.core.gov.Law.resetForNewWorld();
        dev.neoplex.core.trade.TradeManager.resetForNewWorld();
        dev.neoplex.core.market.Vintage.resetForNewWorld();
        dev.neoplex.core.gov.Role.resetForNewWorld();
        dev.neoplex.core.building.BuildingEvents.resetForNewWorld();
        dev.neoplex.core.building.Buildings.resetForNewWorld();
        dev.neoplex.core.building.StorageMarker.resetForNewWorld();
        dev.neoplex.core.land.Outskirts.forget();
        dev.neoplex.core.land.OutskirtsEvents.resetForNewWorld();
        dev.neoplex.core.net.OutskirtsNamePayload.resetForNewWorld();
        dev.neoplex.core.net.Network.resetForNewWorld();
        dev.neoplex.core.land.Plots.PICKED.clear();
        dev.neoplex.core.rules.QuietLines.resetForNewWorld();
        dev.neoplex.core.market.BaseValues.resetForNewWorld();
        if (net.neoforged.fml.ModList.get().isLoaded("ftbquests")) dev.neoplex.core.quest.HarvestSteps.resetForNewWorld();
        Perf.reset();
    }

    /** One-time changes to a world's existing settings, each run once and remembered in the world's data. */
    static void migrate(net.minecraft.server.MinecraftServer server) {
        if (!Gate.on) return;
        var d = dev.neoplex.core.data.PPData.get(server);
        boolean changed = false;
        // Emeralds leave the government market (villagers and loot hand them out freely)
        if (!d.extra.getBoolean("emeraldsOut")) {
            d.extra.putBoolean("emeraldsOut", true);
            changed = true;
            var list = new java.util.ArrayList<String>(Config.RAW_GOODS.get());
            if (list.remove("minecraft:emerald")) Config.RAW_GOODS.set(list);
        }
        // Materials from the pack's other mods join the government market (alloys are priced from what goes into them)
        if (!d.extra.getBoolean("modGoods")) {
            d.extra.putBoolean("modGoods", true);
            changed = true;
            var goods = new java.util.ArrayList<String>(Config.RAW_GOODS.get());
            for (String id : new String[] {"create:andesite_alloy", "create:brass_ingot", "create:rose_quartz", "create:ochrum", "create:crimsite", "create:asurine", "create:veridium", "cgs:lead_ingot", "cgs:sulfur", "cgs:niter", "createbigcannons:cast_iron_ingot", "createbigcannons:bronze_ingot", "createbigcannons:steel_ingot", "createbigcannons:nethersteel_ingot", "createpropulsion:platinum_ingot", "createpropulsion:pine_resin", "aquaculture:neptunium_ingot", "mynethersdelight:hoglin_hide"})
                if (!goods.contains(id)) goods.add(id);
            Config.RAW_GOODS.set(goods);
            var vals = new java.util.ArrayList<String>(Config.BASE_VALUES.get());
            for (String kv : new String[] {"create:andesite_alloy=0.37", "create:brass_ingot=1.9", "create:rose_quartz=9", "createbigcannons:cast_iron_ingot=4.4", "createbigcannons:steel_ingot=4.1", "createbigcannons:nethersteel_ingot=34", "create:ochrum=1.8", "create:crimsite=1.8", "create:asurine=0.8", "create:veridium=1.3", "cgs:lead_ingot=3", "cgs:sulfur=1", "createbigcannons:bronze_ingot=2", "createpropulsion:platinum_ingot=10", "createpropulsion:pine_resin=0.5", "aquaculture:neptunium_ingot=40", "mynethersdelight:hoglin_hide=3"}) {
                String key = kv.substring(0, kv.indexOf('=') + 1);
                if (vals.stream().noneMatch(v -> v.startsWith(key))) vals.add(kv);
            }
            Config.BASE_VALUES.set(vals);
            try { dev.neoplex.core.market.BaseValues.compute(server); } catch (RuntimeException e) { LOGGER.warn("Couldn't work out the new base values yet: {}", e.toString()); }
        }
        // The pack's strongholds come from YUNG's Better Strongholds
        if (!d.extra.getBoolean("betterStrongholds")) {
            d.extra.putBoolean("betterStrongholds", true);
            changed = true;
            var list = new java.util.ArrayList<String>(Config.NEVER_CLAIMABLE_STRUCTURES.get());
            if (!list.contains("betterstrongholds:stronghold")) { list.add("betterstrongholds:stronghold"); Config.NEVER_CLAIMABLE_STRUCTURES.set(list); }
        }
        // Land per chunk got cheaper: move settings still at the old defaults, leave ones an admin changed
        if (!d.extra.getBoolean("landPerChunk32")) {
            d.extra.putBoolean("landPerChunk32", true);
            changed = true;
            if (Config.LAND_BASE_PRICE.get() == 128L) Config.LAND_BASE_PRICE.set(32L);
            if (Math.abs(Config.LAND_PERCENT_PER_OWNED.get() - 5.0) < 1e-9) Config.LAND_PERCENT_PER_OWNED.set(3.56);
            if (Config.WARRANT_PRICE_PER_CHUNK.get() == 1024L) Config.WARRANT_PRICE_PER_CHUNK.set(256L);
            if (Config.PLUNDERER_WARRANT_PRICE_PER_CHUNK.get() == 256L) Config.PLUNDERER_WARRANT_PRICE_PER_CHUNK.set(64L);
            if (Config.PLUNDERER_LAND_FEE_PER_CHUNK.get() == 32L) Config.PLUNDERER_LAND_FEE_PER_CHUNK.set(8L);
        }
        // Government land is drawn in the border glow's blue; its title comes from our language file ("Government Land"), so the claim itself has no name
        if (!d.extra.getBoolean("govLandLook2")) {
            try {
                var cfg = dev.neoplex.core.opac.Opac.api(server).getPlayerConfigs().getServerClaimConfig();
                cfg.tryToSet(xaero.pac.common.server.player.config.api.PlayerConfigOptions.CLAIMS_NAME, "");
                cfg.tryToSet(xaero.pac.common.server.player.config.api.PlayerConfigOptions.CLAIMS_COLOR, 0x8CC8FF);
                d.extra.putBoolean("govLandLook2", true);
                changed = true;
            } catch (Throwable t) {
                LOGGER.warn("Couldn't name government land: {}", t.toString());
            }
        }
        // Fewer chat lines: the quest book already celebrates progress, so "has made the advancement" is off (once; the host can turn it back on)
        if (Gate.on && !d.extra.getBoolean("quietAdvancements")) {
            server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, server);
            d.extra.putBoolean("quietAdvancements", true);
            changed = true;
        }
        // New players start as Settlers now: move servers still on the old Drifter default
        if (!d.extra.getBoolean("settlerStart")) {
            d.extra.putBoolean("settlerStart", true);
            changed = true;
            if ("PLUNDERER".equals(Config.DEFAULT_STATUS.get())) Config.DEFAULT_STATUS.set("PROTECTED");
        }
        // Wood and bamboo are farmed, so they trade at the farmer's market. They stay in rawGoods, which keeps their normal stock and price.
        if (!d.extra.getBoolean("woodToFarm")) {
            d.extra.putBoolean("woodToFarm", true);
            changed = true;
            var farm = new java.util.ArrayList<String>(Config.FARM_GOODS.get());
            for (String g : new String[] {"*:*_log", "-*:stripped_*", "minecraft:crimson_stem", "minecraft:warped_stem", "minecraft:bamboo"}) if (!farm.contains(g)) farm.add(g);
            Config.FARM_GOODS.set(farm);
        }
        // So are these plants and farm animals' hides and feathers. They stay in rawGoods too, for the same reason.
        if (!d.extra.getBoolean("dropsToFarm")) {
            d.extra.putBoolean("dropsToFarm", true);
            changed = true;
            var farm = new java.util.ArrayList<String>(Config.FARM_GOODS.get());
            for (String g : new String[] {"farmersdelight:rice_panicle", "minecraft:kelp", "minecraft:seagrass", "minecraft:poppy", "minecraft:leather", "minecraft:feather", "minecraft:rabbit_hide"}) if (!farm.contains(g)) farm.add(g);
            Config.FARM_GOODS.set(farm);
        }
        // Every mob's drops trade, pufferfish too, and only cheese wheels count as food, not machine wheels
        if (!d.extra.getBoolean("mobDrops")) {
            d.extra.putBoolean("mobDrops", true);
            changed = true;
            var farm = new java.util.ArrayList<String>(Config.FARM_GOODS.get());
            farm.remove("-minecraft:pufferfish");
            if (farm.remove("*:*wheel*")) farm.add("*:*cheese_wheel*");
            for (String g : new String[] {"-solonion:*", "-supplementaries:lumisene_bottle"}) if (!farm.contains(g)) farm.add(g); // lunch boxes hold food, and this bottle isn't worth a Plex
            Config.FARM_GOODS.set(farm);
            var goods = new java.util.ArrayList<String>(Config.RAW_GOODS.get());
            for (String id : new String[] {"minecraft:rabbit_hide", "minecraft:rabbit_foot", "minecraft:magma_cream", "minecraft:breeze_rod", "minecraft:turtle_scute", "minecraft:armadillo_scute", "minecraft:ochre_froglight", "minecraft:pearlescent_froglight", "minecraft:verdant_froglight", "minecraft:snowball", "minecraft:seagrass", "minecraft:poppy", "naturalist:antler", "naturalist:fur", "naturalist:hide", "naturalist:tooth", "naturalist:snail_shell", "naturalist:scorpion_poison_gland", "naturalist:fat", "naturalist:glow_goop", "naturalist:azure_froglass", "naturalist:crimson_froglass", "naturalist:verdant_froglass", "mynethersdelight:strider_rock", "aquaculture:arrau_turtle", "aquaculture:box_turtle", "aquaculture:starshell_turtle"}) if (!goods.contains(id)) goods.add(id);
            Config.RAW_GOODS.set(goods);
            var vals = new java.util.ArrayList<String>(Config.BASE_VALUES.get());
            for (String kv : new String[] {"minecraft:rabbit_hide=0.75", "minecraft:rabbit_foot=4", "minecraft:magma_cream=0.8", "minecraft:breeze_rod=8", "minecraft:turtle_scute=4", "minecraft:armadillo_scute=4", "minecraft:ochre_froglight=2", "minecraft:pearlescent_froglight=2", "minecraft:verdant_froglight=2", "minecraft:seagrass=0.05", "minecraft:poppy=0.05", "minecraft:pufferfish=1", "meadow:raw_buffalo_meat=1", "naturalist:antler=2", "naturalist:fur=1.5", "naturalist:hide=3", "naturalist:tooth=1", "naturalist:snail_shell=1", "naturalist:scorpion_poison_gland=2", "naturalist:fat=1", "naturalist:glow_goop=0.12", "naturalist:azure_froglass=0.5", "naturalist:crimson_froglass=0.5", "naturalist:verdant_froglass=0.5", "mynethersdelight:strider_rock=1", "aquaculture:arrau_turtle=1", "aquaculture:box_turtle=1", "aquaculture:starshell_turtle=1", "farmersdelight:ham=5", "minersdelight:squid=3", "minersdelight:glow_squid=8", "minersdelight:tentacles=0.25", "oceansdelight:tentacles=0.5", "minersdelight:silverfish_eggs=0.25", "ends_delight:shulker_meat=1", "ends_delight:raw_ender_mite_meat=0.5", "ends_delight:enderman_gristle=0.5"}) {
                String key = kv.substring(0, kv.indexOf('=') + 1);
                if (vals.stream().noneMatch(v -> v.startsWith(key))) vals.add(kv);
            }
            Config.BASE_VALUES.set(vals);
            try { dev.neoplex.core.market.BaseValues.compute(server); } catch (RuntimeException e) { LOGGER.warn("Couldn't work out the new base values yet: {}", e.toString()); }
        }
        // Saddles and name tags have recipes now, so they're worth what goes into them
        if (!d.extra.getBoolean("craftedSaddles")) {
            d.extra.putBoolean("craftedSaddles", true);
            changed = true;
            var vals = new java.util.ArrayList<String>(Config.BASE_VALUES.get());
            if (vals.removeAll(java.util.List.of("minecraft:name_tag=16", "minecraft:saddle=24"))) {
                Config.BASE_VALUES.set(vals);
                try { dev.neoplex.core.market.BaseValues.compute(server); } catch (RuntimeException e) { LOGGER.warn("Couldn't work out the new base values yet: {}", e.toString()); }
            }
        }
        // A Vintage takes 2 hours instead of 4, unless an admin picked another length
        if (!d.extra.getBoolean("vintage2Hours")) {
            d.extra.putBoolean("vintage2Hours", true);
            changed = true;
            if (Config.VINTAGE_DAYS.get() == 12) Config.VINTAGE_DAYS.set(6);
        }
        // Each food trades in one form, the one that stacks: these whole ones join, in place of their slices
        if (!d.extra.getBoolean("wholeTarts")) {
            d.extra.putBoolean("wholeTarts", true);
            changed = true;
            var farm = new java.util.ArrayList<String>(Config.FARM_GOODS.get());
            for (String g : new String[] {"bakery:chocolate_gateau", "bakery:chocolate_tart", "bakery:linzer_tart", "bakery:glowberry_tart", "bakery:pudding", "meadow:cheese_tart", "mynethersdelight:bread_loaf"}) if (!farm.contains(g)) farm.add(g);
            Config.FARM_GOODS.set(farm);
            try { dev.neoplex.core.market.BaseValues.compute(server); } catch (RuntimeException e) { LOGGER.warn("Couldn't work out the new base values yet: {}", e.toString()); }
        }
        // Common building stones, clay blocks and bricks trade at the government market
        if (!d.extra.getBoolean("buildingBlocks")) {
            d.extra.putBoolean("buildingBlocks", true);
            changed = true;
            var goods = new java.util.ArrayList<String>(Config.RAW_GOODS.get());
            for (String id : new String[] {"minecraft:granite", "minecraft:diorite", "minecraft:andesite", "minecraft:clay", "minecraft:brick", "minecraft:bricks"}) if (!goods.contains(id)) goods.add(id);
            Config.RAW_GOODS.set(goods);
            try { dev.neoplex.core.market.BaseValues.compute(server); } catch (RuntimeException e) { LOGGER.warn("Couldn't work out the new base values yet: {}", e.toString()); }
        }
        // Raw terrain/mod stones and approved processed blocks join; whole clay block leaves (clay_ball stays)
        if (!d.extra.getBoolean("buildingBlocks2")) {
            d.extra.putBoolean("buildingBlocks2", true);
            changed = true;
            var goods = new java.util.ArrayList<String>(Config.RAW_GOODS.get());
            goods.remove("minecraft:clay");
            for (String id : new String[] {"minecraft:mud", "minecraft:moss_block", "minecraft:grass_block", "minecraft:deepslate", "minecraft:stone", "minecraft:terracotta", "minecraft:dripstone_block", "minecraft:rooted_dirt", "minecraft:podzol", "minecraft:mycelium", "minecraft:packed_mud", "minecraft:mud_bricks", "minecraft:nether_brick", "minecraft:dark_prismarine", "minecraft:sea_lantern", "create:limestone", "create:scoria", "create:scorchia", "meadow:limestone"}) if (!goods.contains(id)) goods.add(id);
            Config.RAW_GOODS.set(goods);
            var vals = new java.util.ArrayList<String>(Config.BASE_VALUES.get());
            for (String kv : new String[] {"minecraft:deepslate=0.1", "minecraft:dripstone_block=0.15", "minecraft:rooted_dirt=0.1", "minecraft:podzol=0.2", "minecraft:mycelium=0.3", "create:limestone=0.15", "create:scoria=0.15", "create:scorchia=0.15", "meadow:limestone=0.15"}) {
                String key = kv.substring(0, kv.indexOf('=') + 1);
                if (vals.stream().noneMatch(v -> v.startsWith(key))) vals.add(kv);
            }
            Config.BASE_VALUES.set(vals);
            try { dev.neoplex.core.market.BaseValues.compute(server); } catch (RuntimeException e) { LOGGER.warn("Couldn't work out the new base values yet: {}", e.toString()); }
        }
        // Whole cakes and leche flan stack to 64 now so every food sells whole; tarts and pudding sell for 3 Plex each
        if (!d.extra.getBoolean("wholeFoods64")) {
            d.extra.putBoolean("wholeFoods64", true);
            changed = true;
            var sliced = new java.util.ArrayList<String>(Config.FARM_SLICED.get());
            sliced.removeAll(java.util.List.of("minecraft:cake", "ubesdelight:ube_cake", "ubesdelight:leche_flan_feast"));
            Config.FARM_SLICED.set(sliced);
            var cuts = new java.util.ArrayList<String>(Config.FARM_CUTS.get());
            cuts.remove("-farmersdelight:cake_slice");
            Config.FARM_CUTS.set(cuts);
            var vals = new java.util.ArrayList<String>(Config.BASE_VALUES.get());
            for (String kv : new String[] {"bakery:chocolate_tart=3", "bakery:linzer_tart=3", "bakery:glowberry_tart=3", "bakery:pudding=3"}) {
                String key = kv.substring(0, kv.indexOf('=') + 1);
                vals.removeIf(v -> v.startsWith(key));
                vals.add(kv);
            }
            Config.BASE_VALUES.set(vals);
            try { dev.neoplex.core.market.BaseValues.compute(server); } catch (RuntimeException e) { LOGGER.warn("Couldn't work out the new base values yet: {}", e.toString()); }
        }
        // The Treasurer does the Economist's work now
        if (dev.neoplex.core.gov.Government.retireEconomist(server)) changed = true;
        if (changed) {
            d.setDirty();
            Config.SPEC.save();
            LOGGER.info("Updated this world's Neoplex settings to the current defaults where they were unchanged");
        }
    }

}

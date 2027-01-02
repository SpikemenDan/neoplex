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
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.OnDatapackSyncEvent e) -> {
            if (Gate.on && e.getPlayer() == null) {
                var srv = e.getPlayerList().getServer();
                dev.neoplex.core.market.ReplacedItems.reload(srv);
                dev.neoplex.core.market.BaseValues.compute(srv);
            }
        });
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
        dev.neoplex.core.market.ReplacedItems.reload(server);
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
        dev.neoplex.core.market.ReplacedItems.resetForNewWorld();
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
        dev.neoplex.core.rules.MobSpawnBalance.resetForNewWorld();
        dev.neoplex.core.compat.CreateMarketBridge.reset();
        dev.neoplex.core.market.BaseValues.resetForNewWorld();
        dev.neoplex.core.server.ServerUpdate.resetForNewWorld();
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
        // Market audit: remove crafted blocks/alloys & unobtainable items, add raw goods, rarity-tiered fish/turtles, seed prices, cuts, and merge pooled stock
        if (!d.extra.getBoolean("marketAuditGroups1")) {
            d.extra.putBoolean("marketAuditGroups1", true);
            changed = true;
            var goods = new java.util.ArrayList<String>(Config.RAW_GOODS.get());
            goods.removeAll(java.util.List.of(
                    "create:andesite_alloy", "create:brass_ingot", "create:rose_quartz",
                    "createbigcannons:cast_iron_ingot", "createbigcannons:bronze_ingot", "createbigcannons:steel_ingot", "createbigcannons:nethersteel_ingot", "cgs:niter",
                    "minecraft:brick", "minecraft:bricks", "minecraft:packed_mud", "minecraft:mud_bricks", "minecraft:nether_brick", "minecraft:dark_prismarine", "minecraft:sea_lantern",
                    "aquaculture:starshell_turtle", "minecraft:melon_slice"));
            for (String id : new String[] {
                    "minecraft:sponge", "minecraft:shroomlight", "minecraft:cobweb", "minecraft:sculk", "minecraft:crimson_nylium", "minecraft:warped_nylium",
                    "meadow:cobbled_limestone", "yungscavebiomes:ancient_sand", "yungscavebiomes:ancient_sandstone", "yungscavebiomes:rare_ice", "supplementaries:ash",
                    "meadow:alpine_salt", "minecraft:echo_shard", "cgs:guano", "minecraft:dragon_breath", "ends_delight:dragon_tooth", "minecraft:wither_rose", "minecraft:heavy_core",
                    "minecraft:melon", "mynethersdelight:powdery_block", "minecraft:mangrove_roots", "naturalist:duck_egg", "minecraft:white_wool",
                    "minecraft:brown_mushroom", "minecraft:red_mushroom", "minecraft:crimson_fungus", "minecraft:warped_fungus",
                    "farmersdelight:straw", "supplementaries:flax", "minecraft:vine", "minecraft:glow_lichen", "minecraft:sea_pickle", "aquaculture:worm", "aquaculture:jellyfish", "aquaculture:goldfish"})
                if (!goods.contains(id)) goods.add(id);
            Config.RAW_GOODS.set(goods);

            var farm = new java.util.ArrayList<String>(Config.FARM_GOODS.get());
            for (String id : new String[] {
                    "mynethersdelight:powdery_block", "minecraft:mangrove_roots", "naturalist:duck_egg", "minecraft:white_wool",
                    "minecraft:brown_mushroom", "minecraft:red_mushroom", "minecraft:crimson_fungus", "minecraft:warped_fungus",
                    "farmersdelight:straw", "supplementaries:flax", "minecraft:vine", "minecraft:glow_lichen", "minecraft:sea_pickle", "aquaculture:worm", "aquaculture:jellyfish", "aquaculture:goldfish"})
                if (!farm.contains(id)) farm.add(id);
            Config.FARM_GOODS.set(farm);

            var cuts = new java.util.ArrayList<String>(Config.FARM_CUTS.get());
            for (String id : new String[] {
                    "minecraft:melon_slice", "aquaculture:fish_fillet_raw", "aquaculture:fish_fillet_cooked",
                    "ubesdelight:ube_cake_slice", "ends_delight:chorus_fruit_pie_slice", "ends_delight:raw_dragon_meat_cuts", "ends_delight:roasted_dragon_meat_cuts", "mynethersdelight:magma_cake_slice"})
                if (!cuts.contains(id)) cuts.add(id);
            Config.FARM_CUTS.set(cuts);

            var imports = new java.util.ArrayList<String>(Config.FARM_IMPORTS.get());
            for (String id : new String[] {"*:*_seeds_red", "*:*_seeds_white", "farm_and_charm:kernels", "minecraft:mangrove_propagule", "-minecraft:torchflower_seeds", "-*:*_bucket"})
                if (!imports.contains(id)) imports.add(id);
            Config.FARM_IMPORTS.set(imports);

            var vals = new java.util.ArrayList<String>(Config.BASE_VALUES.get());
            for (String drop : new String[] {"create:andesite_alloy=", "create:brass_ingot=", "create:rose_quartz=", "createbigcannons:cast_iron_ingot=", "createbigcannons:steel_ingot=", "createbigcannons:nethersteel_ingot=", "aquaculture:starshell_turtle=", "oceansdelight:tentacles="})
                vals.removeIf(v -> v.startsWith(drop));
            vals.removeIf(v -> v.startsWith("aquaculture:arrau_turtle="));
            vals.add("aquaculture:arrau_turtle=2");
            for (String kv : new String[] {
                    "*:*_seeds=0.05", "*:*_seed=0.05", "*:*_seeds_*=0.05", "farm_and_charm:kernels=0.05", "minecraft:mangrove_propagule=0.1",
                    "farmersdelight:rice_panicle=0.5", "minecraft:melon=1", "cgs:guano=0.5",
                    "minecraft:sponge=4", "minecraft:shroomlight=1", "minecraft:cobweb=0.5", "minecraft:sculk=0.25", "minecraft:crimson_nylium=0.2", "minecraft:warped_nylium=0.2",
                    "meadow:cobbled_limestone=0.15", "yungscavebiomes:ancient_sand=0.15", "yungscavebiomes:ancient_sandstone=0.2", "yungscavebiomes:rare_ice=0.4", "supplementaries:ash=0.1",
                    "meadow:alpine_salt=0.5", "minecraft:echo_shard=16", "minecraft:dragon_breath=4", "ends_delight:dragon_tooth=4", "minecraft:wither_rose=4", "minecraft:heavy_core=256",
                    "mynethersdelight:powdery_block=0.5", "minecraft:mangrove_roots=0.2", "naturalist:duck_egg=0.25",
                    "minecraft:brown_mushroom=0.5", "minecraft:red_mushroom=0.5", "minecraft:crimson_fungus=0.5", "minecraft:warped_fungus=0.5",
                    "farmersdelight:straw=0.15", "supplementaries:flax=0.5", "minecraft:vine=0.1", "minecraft:glow_lichen=0.15", "minecraft:sea_pickle=0.25",
                    "aquaculture:worm=0.25", "aquaculture:jellyfish=3", "aquaculture:goldfish=4", "aquaculture:bluegill=1",
                    "aquaculture:atlantic_cod=2.5", "aquaculture:catfish=2.5", "aquaculture:gar=2.5", "aquaculture:bayad=2.5", "aquaculture:tambaqui=2.5", "aquaculture:red_grouper=2.5",
                    "aquaculture:brown_shrooma=3", "aquaculture:red_shrooma=3",
                    "aquaculture:tuna=6", "aquaculture:pacific_halibut=6", "aquaculture:atlantic_halibut=6", "aquaculture:arapaima=6", "aquaculture:capitaine=6", "aquaculture:muskellunge=6"}) {
                String key = kv.substring(0, kv.indexOf('=') + 1);
                if (vals.stream().noneMatch(v -> v.startsWith(key))) vals.add(kv);
            }
            Config.BASE_VALUES.set(vals);
            dev.neoplex.core.market.Warehouse.clearFilterCaches();
            dev.neoplex.core.market.MarketList.resetForNewWorld();
            // Consolidate any pre-existing expectedStock of pooled group members under their canonical pool key
            for (String k : new java.util.ArrayList<>(d.expectedStock.keySet())) {
                String pool = dev.neoplex.core.market.Warehouse.pool(k);
                if (!pool.equals(k)) {
                    long amt = d.expectedStock.remove(k);
                    d.expectedStock.merge(pool, amt, Long::sum);
                }
            }
            try { dev.neoplex.core.market.BaseValues.compute(server); } catch (RuntimeException e) { LOGGER.warn("Couldn't work out the new base values yet: {}", e.toString()); }
        }
        // Canonicalize any pre-existing itemTargets and notBought entries for pooled group members
        if (!d.extra.getBoolean("marketAuditGroups2")) {
            d.extra.putBoolean("marketAuditGroups2", true);
            changed = true;
            var targets = new java.util.ArrayList<String>(Config.ITEM_TARGETS.get());
            boolean targetsChanged = false;
            for (String entry : new java.util.ArrayList<>(targets)) {
                int eq = entry.indexOf('=');
                if (eq <= 0) continue;
                String id = entry.substring(0, eq).trim();
                String pool = dev.neoplex.core.market.Warehouse.pool(id);
                if (!pool.equals(id)) {
                    targets.remove(entry);
                    String prefix = pool + "=";
                    if (targets.stream().noneMatch(t -> t.startsWith(prefix))) targets.add(pool + entry.substring(eq));
                    targetsChanged = true;
                }
            }
            if (targetsChanged) Config.ITEM_TARGETS.set(targets);

            var stopped = new java.util.ArrayList<String>(Config.NOT_BOUGHT.get());
            boolean stoppedChanged = false;
            for (String id : new java.util.ArrayList<>(stopped)) {
                String pool = dev.neoplex.core.market.Warehouse.pool(id);
                if (!pool.equals(id)) {
                    stopped.remove(id);
                    if (!stopped.contains(pool)) stopped.add(pool);
                    stoppedChanged = true;
                }
            }
            if (stoppedChanged) Config.NOT_BOUGHT.set(stopped);
        }
        // Restore 60-minute market hold so newly sold items aren't shown or bought for 60 real minutes
        if (!d.extra.getBoolean("stockHoldRestore60")) {
            d.extra.putBoolean("stockHoldRestore60", true);
            changed = true;
            if (Config.STOCK_HOLD_MINUTES.get() == 0) Config.STOCK_HOLD_MINUTES.set(60);
        }
        // Higher max Vintage market bonus: 200% (3x base price at Vintage 20), with 210% buy surcharge
        if (!d.extra.getBoolean("vintageMaxMarket20")) {
            d.extra.putBoolean("vintageMaxMarket20", true);
            changed = true;
            if (Math.abs(Config.VINTAGE_MAX_BONUS.get() - 0.50) < 1e-9) Config.VINTAGE_MAX_BONUS.set(2.00);
            if (Math.abs(Config.VINTAGE_BUY_SURCHARGE.get() - 0.60) < 1e-9) Config.VINTAGE_BUY_SURCHARGE.set(2.10);
        }
        // One-time switch: Use Portals defaults to My Team on default config and all existing player claims
        if (!d.extra.getBoolean("portalsTeam16")) {
            try {
                dev.neoplex.core.land.LandAccess.migratePortalsToTeam(server);
                d.extra.putBoolean("portalsTeam16", true);
                changed = true;
            } catch (Throwable t) {
                LOGGER.warn("Couldn't migrate portal access to Team: {}", t.toString());
            }
        }
        // Keep Safe Zone hostile mob spawning matched to the admin-only setting (always on by default)
        try {
            dev.neoplex.core.land.LandAccess.applySafeZoneHostileMobs(server, Config.SAFE_ZONE_HOSTILE_MOBS.get());
        } catch (Throwable t) {
            LOGGER.warn("Couldn't apply Safe Zone hostile mob rule: {}", t.toString());
        }
        // Patch 1.6 Create pricing rebalance: fill missing Create intermediates (preserve admin overrides) & soften infinite farmable targets
        boolean recomputeValues = false;
        if (!d.extra.getBoolean("createPricing16")) {
            d.extra.putBoolean("createPricing16", true);
            changed = true;
            recomputeValues = true;
            var vals = new java.util.ArrayList<String>(Config.BASE_VALUES.get());
            for (String kv : new String[] {
                    "create:brass_ingot=6", "create:rose_quartz=4", "create:electron_tube=8",
                    "create:precision_mechanism=24", "create:sturdy_sheet=12", "create:blaze_burner=16",
                    "create:blaze_cake=18", "createbigcannons:steel_ingot=10", "createbigcannons:cast_iron_ingot=4",
                    "createdieselgenerators:diesel_bucket=16", "createdieselgenerators:biodiesel_bucket=14",
                    "createdieselgenerators:gasoline_bucket=18", "aeronautics:levitite=16"}) {
                String key = kv.substring(0, kv.indexOf('=') + 1);
                if (vals.stream().noneMatch(v -> v.startsWith(key))) vals.add(kv);
            }
            Config.BASE_VALUES.set(vals);
            var targets = new java.util.ArrayList<String>(Config.ITEM_TARGETS.get());
            for (String kv : new String[] {
                    "minecraft:cobblestone=auto/16384", "minecraft:gravel=auto/16384",
                    "minecraft:sand=auto/16384", "minecraft:iron_ingot=auto/12000", "minecraft:gold_ingot=auto/8192"}) {
                String key = kv.substring(0, kv.indexOf('=') + 1);
                if (targets.stream().noneMatch(t -> t.startsWith(key))) targets.add(kv);
            }
            Config.ITEM_TARGETS.set(targets);
        }
        // Farmer's market price overhaul: higher base values, cooking markup, deeper dish stock, lower food surcharge
        if (!d.extra.getBoolean("farmMarketOverhaul1")) {
            d.extra.putBoolean("farmMarketOverhaul1", true);
            changed = true;
            recomputeValues = true;
            if (Math.abs(Config.COOKING_MARKUP.get() - 0.0) < 1e-9) Config.COOKING_MARKUP.set(0.2);
            if (Math.abs(Config.DISH_STOCK_SHARE.get() - 0.05) < 1e-9) Config.DISH_STOCK_SHARE.set(0.10);
            if (Math.abs(Config.FOOD_SURCHARGE.get() - 0.2) < 1e-9) Config.FOOD_SURCHARGE.set(0.1);
            var typeCosts = new java.util.ArrayList<String>(Config.RECIPE_TYPE_COSTS.get());
            migratePair(typeCosts, "vinery:wine_fermentation", 2.0, "4.0");
            Config.RECIPE_TYPE_COSTS.set(typeCosts);
            var tags = new java.util.ArrayList<String>(Config.CROP_VALUES.get());
            for (String[] p : new String[][] {
                    {"c:crops", "0.5", "1"}, {"c:mushrooms", "0.5", "1"}, {"c:foods/vegetable", "0.5", "1"},
                    {"c:foods/fruit", "0.5", "1"}, {"c:foods/berry", "0.25", "0.5"},
                    {"c:foods/raw_meat", "1", "2"}, {"c:foods/raw_fish", "1", "2"},
                    {"c:foods/raw_meats", "1", "2"}, {"c:foods/raw_fishes", "1", "2"}})
                migratePair(tags, p[0], Double.parseDouble(p[1]), p[2]);
            Config.CROP_VALUES.set(tags);
            var vals = new java.util.ArrayList<String>(Config.BASE_VALUES.get());
            for (String[] p : new String[][] {
                    {"*:*_log", "0.5", "1"}, {"*:*_stem", "0.5", "1"}, {"*:stripped_*", "0.5", "1"}, {"mynethersdelight:powdery_block", "0.5", "1"},
                    {"minecraft:mangrove_roots", "0.2", "0.4"}, {"minecraft:bamboo", "0.1", "0.25"},
                    {"minecraft:seagrass", "0.05", "0.25"}, {"minecraft:poppy", "0.05", "0.25"},
                    {"minecraft:kelp", "0.1", "0.25"}, {"minecraft:vine", "0.1", "0.25"},
                    {"farmersdelight:straw", "0.15", "0.3"}, {"minecraft:glow_lichen", "0.15", "0.3"}, {"minecraft:sea_pickle", "0.25", "0.5"},
                    {"minecraft:rabbit_hide", "0.75", "1.5"}, {"minecraft:leather", "1.5", "3"}, {"minecraft:feather", "0.25", "0.5"},
                    {"minecraft:egg", "0.25", "0.5"}, {"naturalist:duck_egg", "0.25", "0.5"},
                    {"minecraft:honeycomb", "1", "2"}, {"minecraft:white_wool", "1", "2"},
                    {"minecraft:wheat", "0.5", "1"}, {"minecraft:carrot", "0.5", "1"}, {"minecraft:potato", "0.5", "1"}, {"minecraft:beetroot", "0.5", "1"},
                    {"minecraft:sugar_cane", "0.25", "0.5"}, {"minecraft:pumpkin", "1", "2"}, {"minecraft:melon", "1", "2"}, {"minecraft:melon_slice", "0.15", "0.3"},
                    {"minecraft:brown_mushroom", "0.5", "1"}, {"minecraft:red_mushroom", "0.5", "1"}, {"minecraft:crimson_fungus", "0.5", "1"}, {"minecraft:warped_fungus", "0.5", "1"},
                    {"farmersdelight:rice_panicle", "0.5", "1"}, {"supplementaries:flax", "0.5", "1"},
                    {"minecraft:apple", "0.5", "1"}, {"minecraft:cocoa_beans", "0.5", "1"}, {"minecraft:sweet_berries", "0.25", "0.5"},
                    {"minecraft:nether_wart", "0.5", "1"}, {"minecraft:chorus_fruit", "0.5", "1"},
                    {"minecraft:beef", "1", "2"}, {"minecraft:porkchop", "1", "2"}, {"minecraft:chicken", "1", "2"},
                    {"minecraft:mutton", "1", "2"}, {"minecraft:rabbit", "1", "2"}, {"minecraft:cod", "1", "2"}, {"minecraft:salmon", "1", "2"},
                    {"minecraft:pufferfish", "1", "2"}, {"meadow:raw_buffalo_meat", "1", "2"},
                    {"aquaculture:worm", "0.25", "0.5"}, {"aquaculture:jellyfish", "3", "5"}, {"aquaculture:goldfish", "4", "6"},
                    {"aquaculture:bluegill", "1", "2"},
                    {"aquaculture:atlantic_cod", "2.5", "4"}, {"aquaculture:catfish", "2.5", "4"}, {"aquaculture:gar", "2.5", "4"},
                    {"aquaculture:bayad", "2.5", "4"}, {"aquaculture:tambaqui", "2.5", "4"}, {"aquaculture:red_grouper", "2.5", "4"},
                    {"aquaculture:brown_shrooma", "3", "5"}, {"aquaculture:red_shrooma", "3", "5"},
                    {"aquaculture:tuna", "6", "10"}, {"aquaculture:pacific_halibut", "6", "10"}, {"aquaculture:atlantic_halibut", "6", "10"},
                    {"aquaculture:arapaima", "6", "10"}, {"aquaculture:capitaine", "6", "10"}, {"aquaculture:muskellunge", "6", "10"},
                    {"farmersdelight:ham", "5", "8"}, {"minersdelight:squid", "3", "5"}, {"minersdelight:glow_squid", "8", "12"},
                    {"minersdelight:tentacles", "0.25", "0.5"}, {"minersdelight:silverfish_eggs", "0.25", "0.5"},
                    {"ends_delight:shulker_meat", "1", "2"}, {"ends_delight:raw_ender_mite_meat", "0.5", "1"}, {"ends_delight:enderman_gristle", "0.5", "1"},
                    {"meadow:wooden_*milk_bucket", "0.75", "1.5"}, {"meadow:wooden_water_bucket", "0.25", "0.5"},
                    {"bakery:chocolate_cake", "3", "6"}, {"bakery:chocolate_gateau", "3.5", "7"},
                    {"bakery:strawberry_cake", "3", "6"}, {"bakery:sweetberry_cake", "3", "6"},
                    {"bakery:chocolate_tart", "3", "6"}, {"bakery:linzer_tart", "3", "6"}, {"bakery:glowberry_tart", "3", "6"}, {"bakery:pudding", "3", "6"},
                    {"bakery:*_cake_slice", "0.75", "1.5"}, {"bakery:chocolate_gateau_slice", "0.9", "1.8"},
                    {"bakery:apple_pie_slice", "0.75", "1.5"}, {"bakery:bundt_cake_slice", "0.75", "1.5"},
                    {"bakery:chocolate_tart_slice", "0.75", "1.5"}, {"bakery:glowberry_pie_slice", "0.75", "1.5"},
                    {"bakery:linzer_tart_slice", "0.75", "1.5"}, {"bakery:pudding_slice", "0.5", "1"},
                    {"bakery:*_cupcake", "0.8", "1.6"}, {"bakery:*_glazed_cookie", "0.4", "0.8"},
                    {"bakery:jam_roll", "1.5", "3"}, {"bakery:cornet", "0.3", "0.6"}})
                migratePair(vals, p[0], Double.parseDouble(p[1]), p[2]);
            Config.BASE_VALUES.set(vals);
            dev.neoplex.core.market.Warehouse.clearFilterCaches();
            dev.neoplex.core.market.MarketList.resetForNewWorld();
        }
        if (recomputeValues) {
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

    /** Updates one "key=value" config entry when still at its old default (leaving admin overrides intact), or adds it if absent. */
    private static void migratePair(java.util.List<String> list, String key, double oldVal, String newVal) {
        String prefix = key + "=";
        for (int i = 0; i < list.size(); i++) {
            String e = list.get(i);
            if (!e.startsWith(prefix)) continue;
            try {
                if (Math.abs(Double.parseDouble(e.substring(prefix.length()).trim()) - oldVal) < 1e-9) list.set(i, prefix + newVal);
            } catch (NumberFormatException ignored) {}
            return;
        }
        list.add(prefix + newVal);
    }

}

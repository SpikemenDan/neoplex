package dev.neoplex.core;

import dev.neoplex.core.bank.AtmService;
import dev.neoplex.core.bank.BankMenu;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.rules.BountyService;
import dev.neoplex.core.rules.CombatTracker;
import dev.neoplex.core.rules.DeathService;
import dev.neoplex.core.rules.StatusService;
import dev.neoplex.core.rules.ZoneService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.UUID;

/** Game events wired to the rule services. Registered on the NeoForge bus. */
public final class Events {

    // ---- PvP: safe zones, grace period, combat tag ----

    /** Asked at the very start of a hit, so one that's blocked here does nothing at all: a teammate's (no knockback, fire, fight timer or lost grace) or a cannon's in a Safe Zone. */
    @SubscribeEvent
    public static void onInvulnerabilityCheck(net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent e) {
        if (!e.isInvulnerable() && (dev.neoplex.core.rules.FriendlyFire.blocks(e.getEntity(), e.getSource()) || ZoneService.blocksCannonShot(e.getEntity(), e.getSource()))) e.setInvulnerable(true);
    }

    /** Recruits and pets don't go after their owner's teammates, whose hits and theirs would do nothing. */
    @SubscribeEvent
    public static void onChangeTarget(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent e) {
        if (dev.neoplex.core.rules.FriendlyFire.teammates(e.getEntity(), e.getNewAboutToBeSetTarget())) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent e) {
        long t = System.nanoTime();
        try { onIncomingDamageImpl(e); } finally { Perf.add("incomingDamage", t); }
    }

    private static void onIncomingDamageImpl(LivingIncomingDamageEvent e) {
        // Players and what they own (hired recruits, tamed animals) follow the same safe-zone rules.
        UUID[] sides = CombatTracker.sides(e.getSource(), e.getEntity());
        if (sides == null) return;
        if (ZoneService.blocksSideHit(e.getEntity(), e.getSource().getEntity(), sides[1])) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDamageDealt(LivingDamageEvent.Post e) {
        long t = System.nanoTime();
        try { onDamageDealtImpl(e); } finally { Perf.add("damageDealt", t); }
    }

    private static void onDamageDealtImpl(LivingDamageEvent.Post e) {
        if (e.getNewDamage() <= 0) return;
        UUID[] sides = CombatTracker.sides(e.getSource(), e.getEntity());
        if (sides == null) return;
        ZoneService.hitLanded(sides[0], sides[1], e.getEntity(), e.getSource().getEntity()); // recruits and pets keep their owners' fight going too
        var players = e.getEntity().getServer().getPlayerList();
        ServerPlayer victim = players.getPlayer(sides[0]), attacker = players.getPlayer(sides[1]);
        if (victim == null || attacker == null) return; // the combat tag is for two online players
        CombatTracker.recordHit(victim, attacker);
        dev.neoplex.core.trade.TradeManager.cancelFor(victim.getUUID(), "a fight started");
        dev.neoplex.core.trade.TradeManager.cancelFor(attacker.getUUID(), "a fight started");
    }

    // ---- Government market counters ----

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onRightClickBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        long t = System.nanoTime();
        try { onRightClickBlockImpl(e); } finally { Perf.add("rightClickBlock", t); }
    }

    private static void onRightClickBlockImpl(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (dev.neoplex.core.building.StorageMarker.marking(p.getUUID())) return; // the click marks a storage corner
        var level = p.serverLevel();
        if (dev.neoplex.core.gov.Law.trySearch(p, e.getPos())) { e.setCanceled(true); e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS); return; }
        dev.neoplex.core.building.BuildingEvents.opened(p, e.getPos());
        var state = level.getBlockState(e.getPos());
        if (AtmService.isAtm(state)) {
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            var a = AtmService.atm(level, e.getPos());
            if (a == null) {
                p.displayClientMessage(Component.literal("This ATM isn't set up. Place it again to claim it, or ask an admin to register it on government land."), true);
                return;
            }
            if (p.isShiftKeyDown() && a.owner != null && a.owner.equals(p.getUUID())) AtmService.cycleFee(p, a, level, e.getPos());
            else BankMenu.open(p, AtmService.context(level, e.getPos()));
            return;
        }
        if (AtmService.isGovernmentCash(p.getServer(), dev.neoplex.core.market.Warehouse.key(level, e.getPos()))
                && !AtmService.isOwnerOrGov(p.getServer(), new PPData.Atm(null, 0), p) && !p.isCreative()) {
            e.setCanceled(true);
            p.displayClientMessage(Component.literal("That's the government bank's vault."), true);
            return;
        }
        if (AtmService.atmAbove(level, e.getPos()) != null) { // a cash drawer
            var a = AtmService.atm(level, e.getPos().above());
            if (a == null) return;
            if (!AtmService.isOwnerOrGov(p.getServer(), a, p) && !p.isCreative()) {
                if (a.owner == null || dev.neoplex.core.opac.Opac.isSafeZone(level, e.getPos())) {
                    e.setCanceled(true);
                    p.displayClientMessage(Component.literal("That's the ATM's cash drawer."), true);
                } else if (ROBBED.getOrDefault(p.getUUID() + "|" + e.getPos(), 0L) < System.currentTimeMillis()) {
                    long now = System.currentTimeMillis();
                    ROBBED.values().removeIf(until -> until < now);
                    ROBBED.put(p.getUUID() + "|" + e.getPos(), now + 60_000L);
                    AtmService.robberyOpened(p, level, e.getPos().above(), dev.neoplex.core.market.Warehouse.key(level, e.getPos()), true);
                } else {
                    AtmService.robberyOpened(p, level, e.getPos().above(), dev.neoplex.core.market.Warehouse.key(level, e.getPos()), false); // re-open within a minute: no second alarm
                }
            }
            return;
        }
        if (!state.is(net.minecraft.world.level.block.Blocks.LECTERN)) return;
        String counter = dev.neoplex.core.market.CounterBook.onLectern(p.serverLevel(), e.getPos());
        if (counter == null) {
            // Placing a certified book: refresh its pages once it's on the lectern.
            if (dev.neoplex.core.market.CounterBook.counterOf(p.getServer(), p.getMainHandItem()) != null)
                dev.neoplex.core.market.CounterBook.afterPlace(p.serverLevel(), e.getPos());
            return;
        }
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (dev.neoplex.core.market.CounterBook.isBank(p.getServer(), counter)) {
            String cashed = dev.neoplex.core.market.Shipping.cash(p); // holding a shipping receipt: cash it
            if (cashed != null) { p.sendSystemMessage(dev.neoplex.core.Theme.msg(cashed)); return; }
            var c = PPData.get(p.getServer()).counters.get(counter);
            BankMenu.open(p, c.intake != null ? AtmService.Context.government(c.intake, "Government bank: " + counter) : AtmService.Context.PLAIN, counter, e.getPos());
        }
        else dev.neoplex.core.market.CounterMenu.open(p, counter, e.getPos());
    }

    // ---- Death ----

    /** HIGHEST so the Protected inventory is set aside before Ragdoll Corpse (HIGH) captures it. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent e) {
        if (!e.getEntity().level().isClientSide()) ZoneService.died(e.getEntity()); // fights end with a death
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        var server = player.getServer();
        UUID killer = e.getSource().getEntity() instanceof ServerPlayer k && k != player
                ? k.getUUID() : CombatTracker.recentAttacker(player.getUUID());
        dev.neoplex.core.trade.TradeManager.cancelFor(player.getUUID(), player.getGameProfile().getName() + " died"); // items back first
        DeathService.onDeath(player, killer);
        dropPurse(player); // a Drifter's purse falls with everything else (a Settler's death cost already took its share)
        BountyService.onDeath(server, player, killer);
        dev.neoplex.core.rules.PlacedBounties.onDeath(server, player, killer);
        AtmService.onDeath(server, player, killer);
        CombatTracker.clear(player.getUUID());
    }

    @SubscribeEvent
    public static void onXpDrop(LivingExperienceDropEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && DeathService.keepsXp(p)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && !e.isEndConquered()) DeathService.restore(p);
    }

    // ---- Farm tax ----

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onBlockDrops(net.neoforged.neoforge.event.level.BlockDropsEvent e) {
        long t = System.nanoTime();
        try { onBlockDropsImpl(e); } finally { Perf.add("blockDrops", t); }
    }

    private static void onBlockDropsImpl(net.neoforged.neoforge.event.level.BlockDropsEvent e) {
        if (e.isCanceled()) return;
        dev.neoplex.core.market.Vintage.broken(e.getLevel(), e.getPos(), e.getDrops());
        dev.neoplex.core.gov.FarmTax.crops(e.getLevel(), e.getPos(), e.getState(), e.getDrops());
        dev.neoplex.core.quest.QuestHarvest.broken(e.getLevel(), e.getPos(), e.getState(), e.getBreaker(), e.getDrops());
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onMobDrops(net.neoforged.neoforge.event.entity.living.LivingDropsEvent e) {
        long t = System.nanoTime();
        try { onMobDropsImpl(e); } finally { Perf.add("mobDrops", t); }
    }

    private static void onMobDropsImpl(net.neoforged.neoforge.event.entity.living.LivingDropsEvent e) {
        if (e.isCanceled() || e.getEntity() instanceof net.minecraft.world.entity.player.Player) return;
        if (!(e.getEntity().level() instanceof net.minecraft.server.level.ServerLevel lvl)) return;
        dev.neoplex.core.gov.FarmTax.mobDrops(lvl, e.getEntity().blockPosition(), e.getDrops());
    }

    /** After the farm tax. A Create deployer takes the drops of what it kills for itself, which cancels them here. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST, receiveCanceled = true)
    public static void onMobDropsCounted(net.neoforged.neoforge.event.entity.living.LivingDropsEvent e) {
        if (e.isCanceled() && !(e.getSource().getEntity() instanceof net.neoforged.neoforge.common.util.FakePlayer)) return;
        if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player)) dev.neoplex.core.quest.QuestHarvest.killed(e.getEntity(), e.getSource().getEntity(), e.getDrops(), e.isCanceled());
    }

    @SubscribeEvent
    public static void onFished(net.neoforged.neoforge.event.entity.player.ItemFishedEvent e) {
        dev.neoplex.core.quest.QuestHarvest.caught(e.getEntity(), e.getDrops());
    }

    // ---- Login / logout ----

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            joined(p);
            if (Gate.on) Notify.onJoin(p);
        }
    }

    /** What happens when a player joins, also run for everyone online when the rules are turned on mid-game. */
    public static void joined(ServerPlayer p) {
        PPData d = PPData.get(p.getServer());
        d.player(p.getUUID()).lastName = p.getGameProfile().getName();
        d.player(p.getUUID()).lastSeen = System.currentTimeMillis();
        d.setDirty();
        if (p.isAlive()) DeathService.restore(p); // in case a respawn was missed (crash between death and respawn)
        dev.neoplex.core.economy.Purse.sweep(p);
        dev.neoplex.core.economy.Purse.sync(p);
    }

    // ---- Purse ----

    /** Coins someone picks up go straight into their purse. */
    @SubscribeEvent
    public static void onPickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre e) {
        if (!(e.getPlayer() instanceof ServerPlayer p) || p.isSpectator()) return;
        var item = e.getItemEntity();
        var st = item.getItem();
        if (!dev.neoplex.core.economy.Purse.isCoin(st) || item.hasPickUpDelay()) return;
        if (item.getTarget() != null && !item.getTarget().equals(p.getUUID())) return;
        int n = st.getCount();
        if (item.getOwner() != p) dev.neoplex.core.economy.Statement.add(p.server, p.getUUID(), dev.neoplex.core.economy.Statement.Kind.FOUND, (long) n * dev.neoplex.core.economy.Economies.coins().get(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString()));
        dev.neoplex.core.economy.Purse.add(p, st);
        p.take(item, n);
        item.discard();
        e.setCanPickup(net.neoforged.neoforge.common.util.TriState.FALSE);
        dev.neoplex.core.economy.Purse.sync(p);
    }

    /** A Drifter's purse drops where they died, so others can loot it. */
    static void dropPurse(ServerPlayer p) {
        if (PPData.get(p.getServer()).player(p.getUUID()).status == dev.neoplex.core.data.Status.PROTECTED) return; // a Settler keeps what the death cost left
        if (!p.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY))
            dev.neoplex.core.economy.Statement.add(p.server, p.getUUID(), dev.neoplex.core.economy.Statement.Kind.DROPPED, dev.neoplex.core.economy.Economies.get().carried(p));
        for (var st : dev.neoplex.core.economy.Purse.empty(p))
            if (!p.getInventory().add(st)) p.drop(st, true, false);
        dev.neoplex.core.economy.Purse.sync(p);
    }

    @SubscribeEvent
    public static void onContainerClose(net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Close e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            AtmService.robberyClosed(p);
            AtmService.noteDrawersIn(p, e.getContainer());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        dev.neoplex.core.trade.TradeManager.cancelFor(p.getUUID(), p.getGameProfile().getName() + " left");
        PPData d = PPData.get(p.getServer());
        d.player(p.getUUID()).lastSeen = System.currentTimeMillis();
        d.setDirty();
        dev.neoplex.core.gov.Government.forget(p.getUUID());
        if (CombatTracker.isTagged(p.getUUID()) && p.isAlive() && !p.isCreative() && !p.isSpectator()) {
            p.getServer().getPlayerList().broadcastSystemMessage(
                    Component.literal(p.getGameProfile().getName() + " logged out during a fight and died.").withStyle(ChatFormatting.RED), false);
            p.kill(); // same death rules as any other death; leaves a corpse for Plunderers
        }
        CombatTracker.clear(p.getUUID());
        ZoneService.forget(p.getUUID());
        dev.neoplex.core.land.LandNames.forget(p.getUUID());
        dev.neoplex.core.gov.Law.forget(p.getUUID());
        dev.neoplex.core.hud.BalanceSidebar.forget(p.getUUID());
        dev.neoplex.core.land.OutskirtsEvents.forget(p.getUUID());
        dev.neoplex.core.net.OutskirtsNamePayload.forget(p.getUUID());
        dev.neoplex.core.building.StorageMarker.forget(p.getUUID());
        dev.neoplex.core.rules.HoeArea.forget(p.getUUID());
        dev.neoplex.core.rules.QuietLines.forget(p.getUUID());
    }

    // ---- Ticks ----

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        long t = System.nanoTime();
        try { onPlayerTickImpl(e); } finally { Perf.add("playerTick", t); }
    }

    private static void onPlayerTickImpl(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (dev.neoplex.core.hud.BalanceSidebar.crossedChunk(p)) { // a new place shows at once, with its countdown
            ZoneService.tick(p);
            dev.neoplex.core.hud.BalanceSidebar.show(p);
        }
        if (p.tickCount % 10 == 0) {
            ZoneService.tick(p);
            dev.neoplex.core.land.LandNames.tick(p);
        }
        dev.neoplex.core.market.Vintage.pending(p);
        if (p.tickCount % 100 == 0) dev.neoplex.core.market.Vintage.tickPlayer(p);
    }

    @SubscribeEvent
    public static void onEntityJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide() && e.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity ie)
            dev.neoplex.core.market.Vintage.touch(ie.getItem(), e.getLevel()); // cheese gets the Vintage it was made in
    }

    @SubscribeEvent
    public static void onCrafted(net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent e) {
        if (e.getEntity().level().isClientSide()) return;
        net.minecraft.world.item.ItemStack out = e.getCrafting();
        if (!dev.neoplex.core.market.Vintage.cheese(out)) return;
        long made = dev.neoplex.core.market.Vintage.NONE;
        for (int i = 0; i < e.getInventory().getContainerSize() && made == dev.neoplex.core.market.Vintage.NONE; i++) made = dev.neoplex.core.market.Vintage.made(e.getInventory().getItem(i));
        if (made != dev.neoplex.core.market.Vintage.NONE) {
            dev.neoplex.core.market.Vintage.stamp(out, made, e.getEntity().level()); // slices keep the wheel's age
            if (e.getEntity() instanceof ServerPlayer sp) dev.neoplex.core.market.Vintage.crafted(sp, made, out);
        } else dev.neoplex.core.market.Vintage.touch(out, e.getEntity().level());
    }

    @SubscribeEvent
    public static void onEaten(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish e) {
        if (!e.getEntity().level().isClientSide()) dev.neoplex.core.market.Vintage.eaten(e.getEntity(), e.getItem());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post e) {
        var server = e.getServer();
        Perf.run("HoeArea", () -> dev.neoplex.core.rules.HoeArea.tick(server));
        if (server.getTickCount() % 10 == 0) Perf.run("StorageMarker", () -> dev.neoplex.core.building.StorageMarker.tick(server));
        if (server.getTickCount() % 20 != 0) return;
        Perf.run("ServerUpdate", () -> dev.neoplex.core.server.ServerUpdate.tick(server));
        Perf.run("StatusService", () -> StatusService.applyDue(server));
        Perf.run("BountyService", () -> BountyService.tick(server));
        Perf.run("BalanceSidebar", () -> dev.neoplex.core.hud.BalanceSidebar.tick(server));
        Perf.run("QuestHarvest", () -> dev.neoplex.core.quest.QuestHarvest.tick(server));
        Perf.run("Warehouse", () -> dev.neoplex.core.market.Warehouse.tick(server));
        Perf.run("Warrants", () -> dev.neoplex.core.gov.Law.tick(server));
        if (server.getTickCount() % 100 == 0) Perf.run("AtmDrawers", () -> AtmService.watchDrawers(server));
        if (server.getTickCount() % 100 == 20) dev.neoplex.core.quest.QuestMoney.applyPerPlayer(server);
        switch (server.getTickCount() % 1200) {
            case 0 -> Perf.run("PriceHistory", () -> dev.neoplex.core.market.PriceHistory.tick(server));
            case 100 -> Perf.run("Government", () -> dev.neoplex.core.gov.Government.minute(server));
            case 200 -> Perf.run("ProtectionFee", () -> dev.neoplex.core.rules.ProtectionFee.tick(server));
            case 300 -> Perf.run("PriceIndex", () -> dev.neoplex.core.gov.PriceIndex.tick(server));
            case 400 -> Perf.run("FarmTax", () -> dev.neoplex.core.gov.FarmTax.tick(server));
            case 500 -> Perf.run("RogueLand", () -> dev.neoplex.core.land.PlundererLand.tick(server));
            case 600 -> Perf.run("CounterBook", () -> dev.neoplex.core.market.CounterBook.tick(server));
            case 700 -> Perf.run("Buildings", () -> dev.neoplex.core.building.Buildings.tick(server));
            case 800 -> Perf.run("Shipping", () -> {
                dev.neoplex.core.market.Shipping.tick(server);
                dev.neoplex.core.market.Contracts.tick(server);
            });
            case 900 -> Perf.run("Docks", () -> dev.neoplex.core.market.Shipping.processDocks(server));
            case 1000 -> Perf.run("EconomyDaily", () -> dev.neoplex.core.market.EconomyDaily.tick(server));
            case 1100 -> Perf.run("NetWorthBoard", () -> dev.neoplex.core.hud.NetWorthBoard.tick(server));
            default -> {}
        }
    }

    // ---- Bank terminals ----

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        long t = System.nanoTime();
        try { onPlaceImpl(e); } finally { Perf.add("place", t); }
    }

    private static void onPlaceImpl(BlockEvent.EntityPlaceEvent e) {
        if (e.getEntity() instanceof ServerPlayer cp)
            dev.neoplex.core.market.Vintage.placed(cp, e.getPos(), net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(e.getPlacedBlock().getBlock()).toString());
        if (e.getEntity() instanceof ServerPlayer bp) dev.neoplex.core.building.BuildingEvents.placed(bp, e.getPos());
        if (!(e.getEntity() instanceof ServerPlayer p) || !AtmService.isAtm(e.getPlacedBlock())) return;
        if (Config.TERMINALS_GOVERNMENT_ONLY.get() && !p.hasPermissions(2)) {
            e.setCanceled(true);
            dev.neoplex.core.Notify.bar(p, "Only the government can build bank terminals.");
            return;
        }
        AtmService.onPlaced(p, p.serverLevel(), e.getPos());
    }

    private static final java.util.Map<String, Long> ROBBED = new java.util.HashMap<>();

    /** Breaking an ATM or its drawer that isn't yours is a robbery. LOWEST: claim protection gets its say first. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent e) {
        long t = System.nanoTime();
        try { onBreakImpl(e); } finally { Perf.add("break", t); }
    }

    private static void onBreakImpl(BlockEvent.BreakEvent e) {
        if (e.isCanceled() || !(e.getPlayer() instanceof ServerPlayer p) || !(e.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var pos = e.getPos();
        if (AtmService.isGovernmentCash(p.getServer(), dev.neoplex.core.market.Warehouse.key(level, pos))
                && !AtmService.isOwnerOrGov(p.getServer(), new PPData.Atm(null, 0), p) && !p.isCreative()) {
            e.setCanceled(true);
            return;
        }
        boolean atm = AtmService.isAtm(e.getState());
        String atmKey = atm ? dev.neoplex.core.market.Warehouse.key(level, pos) : AtmService.atmAbove(level, pos);
        if (atmKey == null) return;
        var atmPos = atm ? pos : pos.above();
        var a = AtmService.savedAtm(p.getServer(), atmKey);
        if (a == null) a = AtmService.onGovernmentLand(level, atmPos) ? new PPData.Atm(null, 0) : null;
        if (a == null) return; // unconfigured non-government terminal/drawer: no robbery or government lock
        if (!AtmService.isOwnerOrGov(p.getServer(), a, p) && !p.isCreative()
                && (a.owner == null || dev.neoplex.core.opac.Opac.isSafeZone(level, pos))) {
            e.setCanceled(true); // government ATMs and anything on claimed land can't be robbed
            return;
        }
        if (!AtmService.isOwnerOrGov(p.getServer(), a, p) && !p.isCreative()) {
            long inDrawer = AtmService.drawerValue(p.getServer(), dev.neoplex.core.market.Warehouse.key(level, atmPos.below()));
            AtmService.robbery(p, level, atmPos, inDrawer, atm ? 0 : inDrawer); // breaking the drawer spills it all; the terminal alone holds no coins
        }
        AtmService.forgetDrawer(dev.neoplex.core.market.Warehouse.key(level, atmPos.below())); // a player broke it: handled above
        if (atm) { PPData.get(p.getServer()).atms.remove(atmKey); PPData.get(p.getServer()).setDirty(); }
    }

    @SubscribeEvent
    public static void onDatapackSync(net.neoforged.neoforge.event.OnDatapackSyncEvent e) {
        if (e.getPlayer() == null) AtmService.removeRecipes(e.getPlayerList().getServer());
    }

    private Events() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        ROBBED.clear();
    }
}

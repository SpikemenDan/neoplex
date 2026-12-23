package dev.neoplex.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.bank.BankMenu;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Economy;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.land.LandRules;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.BountyService;
import dev.neoplex.core.rules.StatusService;
import dev.neoplex.core.rules.ZoneService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands.CommandSelection;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.time.Duration;
import java.util.HashMap;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Player commands: /pp, /pp status, /pp debt pay, /bank, /trade, /price, /economy, /chart, /land price, /bounty.
 * Admin commands (permission level 2, so LuckPerms can grant them): /ppadmin ...
 * Text is plain English (Component.literal) because clients don't have this mod's language files.
 */
public final class Commands {

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();

        d.register(literal("pp")
                .executes(Commands::info)
                .then(literal("status")
                        .then(literal("protected").executes(c -> requestStatus(c, Status.PROTECTED)))
                        .then(literal("rogue").executes(c -> requestStatus(c, Status.PLUNDERER)))
                        .then(literal("plunderer").executes(c -> requestStatus(c, Status.PLUNDERER)))
                        .then(literal("settler").executes(c -> requestStatus(c, Status.PROTECTED)))
                        .then(literal("drifter").executes(c -> requestStatus(c, Status.PLUNDERER))))
                .then(literal("debt").then(literal("pay")
                        .then(argument("amount", LongArgumentType.longArg(1)).executes(Commands::payDebt)))));


        d.register(literal("trade")
                .then(literal("accept").then(argument("player", EntityArgument.player()).executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.trade.TradeManager.accept(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player")));
                    return 1;
                })))
                .then(literal("deny").then(argument("player", EntityArgument.player()).executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.trade.TradeManager.deny(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player")));
                    return 1;
                })))
                .then(argument("player", EntityArgument.player()).executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.trade.TradeManager.request(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player")));
                    return 1;
                })));

        MarketCommands.register(d, e.getBuildContext());
        GovCommands.register(d);
        ConfigCommands.register(d);
        ShipCommands.register(d);

        d.register(literal("economy").executes(c -> {
            dev.neoplex.core.market.EconomyMenu.open(c.getSource().getPlayerOrException());
            return 1;
        }));

        var chart = literal("chart").executes(c -> chartHeld(c, "24h"));
        for (String r : new String[]{"24h", "7d", "all"}) {
            chart.then(literal(r).executes(c -> chartHeld(c, r)));
        }
        var chartEconomy = literal("economy").executes(c -> chartKey(c, dev.neoplex.core.market.PriceHistory.ECONOMY, "Economy index", "24h"));
        var chartVolume = literal("volume").executes(c -> chartKey(c, dev.neoplex.core.market.PriceHistory.VOLUME, "Money traded", "24h"));
        var chartItem = argument("item", net.minecraft.commands.arguments.item.ItemArgument.item(e.getBuildContext()))
                .executes(c -> chartItem(c, "24h"));
        for (String r : new String[]{"24h", "7d", "all"}) {
            chartEconomy.then(literal(r).executes(c -> chartKey(c, dev.neoplex.core.market.PriceHistory.ECONOMY, "Economy index", r)));
            chartVolume.then(literal(r).executes(c -> chartKey(c, dev.neoplex.core.market.PriceHistory.VOLUME, "Money traded", r)));
            chartItem.then(literal(r).executes(c -> chartItem(c, r)));
        }
        var chartMoney = literal("money").executes(c -> chartKey(c, dev.neoplex.core.market.PriceHistory.MONEY + "treasury", "Treasury", "24h"));
        for (String what : new String[]{"treasury", "banks", "coins", "debt"}) {
            var w = literal(what).executes(c -> chartKey(c, dev.neoplex.core.market.PriceHistory.MONEY + what, cap(what), "24h"));
            for (String r : new String[]{"24h", "7d", "all"}) w.then(literal(r).executes(c -> chartKey(c, dev.neoplex.core.market.PriceHistory.MONEY + what, cap(what), r)));
            chartMoney.then(w);
        }
        d.register(chart.then(chartEconomy).then(chartVolume).then(chartMoney).then(literal("item").then(chartItem)));

        d.register(literal("land").then(literal("price").executes(Commands::landPrice))
                .then(literal("name").then(argument("name", StringArgumentType.greedyString()).executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.land.LandNames.rename(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "name")));
                    return 1;
                })))
                .then(literal("section").then(argument("name", StringArgumentType.greedyString()).executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.land.LandNames.section(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "name")));
                    return 1;
                }))));

        java.util.function.Predicate<net.minecraft.commands.CommandSourceStack> lawman = s -> s.hasPermission(2) || (s.getPlayer() != null
                && (dev.neoplex.core.gov.Government.can(s.getServer(), s.getPlayer().getUUID(), dev.neoplex.core.gov.Role.Perm.COURT)
                || dev.neoplex.core.gov.Government.can(s.getServer(), s.getPlayer().getUUID(), dev.neoplex.core.gov.Role.Perm.ENFORCE)));
        d.register(literal("warrant").requires(lawman).executes(c -> say(c, dev.neoplex.core.gov.Law.list(c.getSource().getServer())))
                .then(literal("list").executes(c -> say(c, dev.neoplex.core.gov.Law.list(c.getSource().getServer()))))
                .then(literal("issue").requires(s -> s.hasPermission(2) || (s.getPlayer() != null
                                && dev.neoplex.core.gov.Government.can(s.getServer(), s.getPlayer().getUUID(), dev.neoplex.core.gov.Role.Perm.COURT)))
                        .then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                .then(argument("permissions", StringArgumentType.word())
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(new String[]{"move", "search", "seize", "break", "all", "move,search", "search,seize"}, b))
                                        .then(argument("hours", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                                .then(argument("reason", StringArgumentType.greedyString()).executes(c -> warrantIssue(c, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "hours")))))
                                        .then(argument("reason", StringArgumentType.greedyString()).executes(c -> warrantIssue(c, Config.WARRANT_DEFAULT_HOURS.get()))))))
                .then(literal("revoke").requires(s -> s.hasPermission(2) || (s.getPlayer() != null
                                && dev.neoplex.core.gov.Government.can(s.getServer(), s.getPlayer().getUUID(), dev.neoplex.core.gov.Role.Perm.COURT)))
                        .then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).executes(c -> {
                            var g = net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(c, "player").iterator().next();
                            return say(c, dev.neoplex.core.gov.Law.revoke(c.getSource().getServer(), c.getSource().getTextName(), g.getId(), g.getName()));
                        }))));

        d.register(literal("bounty").executes(c -> {
            c.getSource().sendSystemMessage(BountyService.describe(c.getSource().getServer()));
            return 1;
        }));

        d.register(literal("ppadmin").requires(s -> s.hasPermission(2))
                .then(literal("owner").executes(c -> {
                    // Who owns the nearest mob? Checks that hired NPCs (e.g. recruits) are recognised as a player's.
                    var src = c.getSource();
                    var box = net.minecraft.world.phys.AABB.ofSize(src.getPosition(), 16, 16, 16);
                    var list = src.getLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box, le -> !(le instanceof net.minecraft.world.entity.player.Player));
                    list.sort(java.util.Comparator.comparingDouble(le -> le.distanceToSqr(src.getPosition())));
                    if (list.isEmpty()) { src.sendSystemMessage(dev.neoplex.core.Theme.msg("No mob within 8 blocks.")); return 0; }
                    var le = list.get(0);
                    java.util.UUID owner = dev.neoplex.core.rules.Owners.of(le);
                    src.sendSystemMessage(dev.neoplex.core.Theme.msg(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(le.getType())
                            + (owner == null ? " has no owner" : " is owned by " + owner) + "."));
                    return 1;
                }))
                .then(literal("values")
                        .then(literal("recompute").executes(c -> {
                            dev.neoplex.core.market.BaseValues.compute(c.getSource().getServer());
                            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Base values worked out again from the config and recipes."));
                            return 1;
                        }))
                        .then(literal("export").executes(c -> {
                            try {
                                var out = dev.neoplex.core.market.BaseValues.export(c.getSource().getServer());
                                c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Wrote every item's base value to " + out.getFileName()));
                                return 1;
                            } catch (java.io.IOException ex) {
                                c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Couldn't write the file: " + ex.getMessage()));
                                return 0;
                            }
                        })))
                .then(literal("setstatus").then(argument("player", EntityArgument.player())
                        .then(literal("protected").executes(c -> forceStatus(c, Status.PROTECTED)))
                        .then(literal("rogue").executes(c -> forceStatus(c, Status.PLUNDERER)))
                        .then(literal("plunderer").executes(c -> forceStatus(c, Status.PLUNDERER)))
                        .then(literal("settler").executes(c -> forceStatus(c, Status.PROTECTED)))
                        .then(literal("drifter").executes(c -> forceStatus(c, Status.PLUNDERER)))))
                .then(literal("warrant").then(argument("player", EntityArgument.player())
                        .then(literal("land").then(argument("chunks", IntegerArgumentType.integer(0)).executes(Commands::grantLandWarrant)))
                        .then(argument("dimension", DimensionArgument.dimension())
                                .then(argument("chunks", IntegerArgumentType.integer(0)).executes(Commands::grantWarrant)))))
                .then(literal("debt").then(argument("player", EntityArgument.player())
                        .then(argument("amount", LongArgumentType.longArg(0)).executes(Commands::setDebt))))
                .then(literal("pay").then(argument("player", EntityArgument.player())
                        .then(argument("amount", LongArgumentType.longArg(1)).executes(Commands::adminPay))))
                .then(literal("bounty")
                        .then(literal("start").executes(c -> startBounty(c, null))
                                .then(argument("player", EntityArgument.player())
                                        .executes(c -> startBounty(c, EntityArgument.getPlayer(c, "player")))))
                        .then(literal("clear").executes(c -> {
                            BountyService.clear(c.getSource().getServer());
                            c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Bounty cleared."), true);
                            return 1;
                        })))
                .then(literal("automation")
                        .then(literal("stations").executes(c -> {
                            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Delight block entities:\n  " + String.join("\n  ", HandmadeFood.delightTypes())));
                            return 1;
                        }))
                        .then(literal("probe").then(argument("pos", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos()).executes(c -> {
                            var pos = net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(c, "pos");
                            var h = c.getSource().getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos, net.minecraft.core.Direction.UP);
                            String fan = HandmadeFood.fanCooks(c.getSource().getLevel());
                            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Machine view of " + pos.toShortString() + ": " + (h == null ? "no inventory" : h.getSlots() + " slots") + ". Fan smoking raw beef: " + fan));
                            return 1;
                        })))
                        .then(literal("reload").executes(c -> {
                            int n = HandmadeFood.reload();
                            c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Machines are blocked from " + n + " cooking station type(s)."), true);
                            return 1;
                        })))
                .then(literal("perf").executes(c -> {
                            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(Perf.report()));
                            return 1;
                        })
                        .then(literal("reset").executes(c -> {
                            Perf.reset();
                            c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Neoplex Core timings reset."), true);
                            return 1;
                        })))
                .then(literal("landfee").then(literal("bill").executes(c -> {
                    long t = dev.neoplex.core.land.PlundererLand.bill(c.getSource().getServer());
                    c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Billed Drifter land fees: " + Economies.fmt(t) + "."), true);
                    return 1;
                })))
                .then(literal("selftest").then(literal("credit").executes(c -> {
                    if (!net.neoforged.fml.ModList.get().isLoaded("numismatics")) {
                        c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Numismatics isn't installed."));
                        return 0;
                    }
                    var lines = dev.neoplex.core.bank.CreditSelfTest.run(c.getSource().getServer());
                    lines.forEach(l -> c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(l), false));
                    return lines.stream().allMatch(l -> l.startsWith("PASS")) ? 1 : 0;
                })))
                .then(literal("info").then(argument("player", EntityArgument.player())
                        .executes(c -> info(c.getSource(), EntityArgument.getPlayer(c, "player"))))));
    }

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(msg), false);
        return 1;
    }

    private static int warrantIssue(CommandContext<CommandSourceStack> c, int hours) throws CommandSyntaxException {
        var g = net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(c, "player").iterator().next();
        int h = Math.min(hours, Config.WARRANT_MAX_HOURS.get());
        return say(c, dev.neoplex.core.gov.Law.issue(c.getSource().getServer(), c.getSource().getTextName(), g.getId(), g.getName(),
                StringArgumentType.getString(c, "permissions"), h, StringArgumentType.getString(c, "reason")));
    }

    private static int info(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return info(c.getSource(), c.getSource().getPlayerOrException());
    }

    private static int info(CommandSourceStack src, ServerPlayer p) {
        var server = src.getServer();
        PlayerRecord r = PPData.get(server).player(p.getUUID());
        Economy eco = Economies.get();
        StringBuilder sb = new StringBuilder();
        sb.append(p.getGameProfile().getName()).append(": ").append(r.status.pretty());
        if (r.pendingStatus != null) {
            Duration left = Duration.ofMillis(Math.max(0, r.switchAtMillis - System.currentTimeMillis()));
            sb.append(" (becoming ").append(r.pendingStatus.pretty()).append(" in ")
              .append(left.toHours()).append("h ").append(left.toMinutesPart()).append("m)");
        }
        sb.append("\nBank: ").append(Economies.fmt(eco.bank(p.getUUID())))
          .append("  Carried: ").append(Economies.fmt(eco.carried(p)))
          .append("  Debt: ").append(Economies.fmt(r.debt));
        sb.append("\nZone: ").append(ZoneService.inSafeZone(p) ? "safe" : "Rogue Lands");
        src.sendSystemMessage(dev.neoplex.core.Theme.msg(sb.toString()));
        return 1;
    }

    private static int requestStatus(CommandContext<CommandSourceStack> c, Status s) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        c.getSource().sendSystemMessage(StatusService.request(c.getSource().getServer(), p, s));
        return 1;
    }

    private static int payDebt(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var server = c.getSource().getServer();
        PPData d = PPData.get(server);
        PlayerRecord r = d.player(p.getUUID());
        long amount = Math.min(LongArgumentType.getLong(c, "amount"), r.debt);
        if (amount <= 0) {
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("You have no debt."));
            return 0;
        }
        if (!Payments.tryCharge(server, p, amount, dev.neoplex.core.economy.Treasury.DEBT_REPAID)) {
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("You don't have " + Economies.fmt(amount) + "."));
            return 0;
        }
        r.debt -= amount;
        dev.neoplex.core.economy.Treasury.vanishRepaid(server, r, amount);
        d.setDirty();
        c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Paid " + Economies.fmt(amount) + ". Debt left: " + Economies.fmt(r.debt) + "."));
        return 1;
    }

    /** Prices are only ever shown for the chunk you're standing in. */
    private static int landPrice(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var server = c.getSource().getServer();
        ServerLevel level = p.serverLevel();
        ChunkPos cp = p.chunkPosition();
        if (Opac.owner(level, p.blockPosition()) != null) {
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("This chunk is already owned."));
            return 0;
        }
        LandRules.Verdict verdict = LandRules.check(server, p.getUUID(), level, cp.x, cp.z);
        if (verdict == LandRules.Verdict.NEEDS_LAND_WARRANT) {
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Drifters need a land warrant from the government to buy land. With one, this chunk would cost "
                    + Economies.fmt(LandRules.price(server, p.getUUID(), level, cp.x, cp.z)) + " plus " + Economies.fmt(LandRules.plundererFee(server)) + " a day."));
            return 0;
        }
        if (verdict != LandRules.Verdict.OK) {
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(Config.REFUSAL_MESSAGE.get()));
            return 0;
        }
        long price = LandRules.price(server, p.getUUID(), level, cp.x, cp.z);
        String extra = StatusService.status(server, p.getUUID()) == Status.PLUNDERER
                ? " Drifter land also costs " + Economies.fmt(LandRules.plundererFee(server)) + " a day per chunk." : "";
        c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("This chunk costs " + Economies.fmt(price) + " for you." + extra));
        return 1;
    }

    private static int forceStatus(CommandContext<CommandSourceStack> c, Status s) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        StatusService.forceSet(c.getSource().getServer(), p.getUUID(), s);
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(p.getGameProfile().getName() + " is now " + s.pretty() + "."), true);
        return 1;
    }

    static int grantWarrant(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        String dim = DimensionArgument.getDimension(c, "dimension").dimension().location().toString();
        int chunks = IntegerArgumentType.getInteger(c, "chunks");
        PPData d = PPData.get(c.getSource().getServer());
        d.warrants.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).put(dim, chunks);
        d.setDirty();
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Warrant: " + p.getGameProfile().getName() + " may claim " + chunks + " chunks in " + dim + "."), true);
        return 1;
    }

    static int grantLandWarrant(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        int chunks = IntegerArgumentType.getInteger(c, "chunks");
        PPData d = PPData.get(c.getSource().getServer());
        d.warrants.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).put(LandRules.LAND_WARRANT, chunks);
        d.setDirty();
        dev.neoplex.core.market.Warehouse.log(c.getSource().getServer(), "[gov] " + c.getSource().getTextName() + " gave " + p.getGameProfile().getName() + " a land warrant for " + chunks + " chunks");
        p.sendSystemMessage(dev.neoplex.core.Theme.msg("You have a land warrant: you may buy " + chunks + " chunk(s) as a Drifter. Drifter land costs "
                + Economies.fmt(LandRules.plundererFee(c.getSource().getServer())) + " a day per chunk."));
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Land warrant: " + p.getGameProfile().getName() + " may buy " + chunks + " chunks as a Drifter."), true);
        return 1;
    }

    private static int setDebt(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        long amount = LongArgumentType.getLong(c, "amount");
        PPData d = PPData.get(c.getSource().getServer());
        d.player(p.getUUID()).debt = amount;
        d.player(p.getUUID()).vanishDebt = Math.min(d.player(p.getUUID()).vanishDebt, amount);
        d.setDirty();
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(p.getGameProfile().getName() + "'s debt set to " + Economies.fmt(amount) + "."), true);
        return 1;
    }

    /** Government payment from the treasury: pays debt first if configured, the rest into the bank. */
    private static int adminPay(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        long amount = LongArgumentType.getLong(c, "amount");
        long paid = dev.neoplex.core.economy.Treasury.payOut(c.getSource().getServer(), dev.neoplex.core.economy.Treasury.ADMIN_PAY, p.getUUID(), amount);
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Paid " + p.getGameProfile().getName() + " " + Economies.fmt(paid) + " from the treasury" + (paid < amount ? " (the treasury ran short)" : "") + "."), true);
        return 1;
    }

    private static int startBounty(CommandContext<CommandSourceStack> c, ServerPlayer target) {
        ServerPlayer t = BountyService.start(c.getSource().getServer(), target);
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(t == null ? "Nobody online to put a bounty on." : "Bounty started on " + t.getGameProfile().getName() + "."), true);
        return t == null ? 0 : 1;
    }

    private Commands() {}

    private static int chartHeld(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, String range) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var held = p.getMainHandItem();
        if (held.isEmpty() || held.is(net.minecraft.world.item.Items.FILLED_MAP)) {
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Hold an item to chart its price, or use /chart item <item>, /chart economy or /economy."));
            return 0;
        }
        dev.neoplex.core.market.ChartMap.show(p, dev.neoplex.core.market.PriceBook.id(held), held.getItem().getDescription().getString(),
                dev.neoplex.core.market.ChartMap.Range.parse(range));
        return 1;
    }

    private static int chartItem(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, String range) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var item = net.minecraft.commands.arguments.item.ItemArgument.getItem(c, "item").getItem();
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
        dev.neoplex.core.market.ChartMap.show(c.getSource().getPlayerOrException(), id, item.getDescription().getString(),
                dev.neoplex.core.market.ChartMap.Range.parse(range));
        return 1;
    }

    private static int chartKey(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, String key, String name, String range) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        dev.neoplex.core.market.ChartMap.show(c.getSource().getPlayerOrException(), key, name, dev.neoplex.core.market.ChartMap.Range.parse(range));
        return 1;
    }

    private static String cap(String s) {
        return switch (s) { case "banks" -> "Money in banks"; case "coins" -> "Coins in circulation"; case "debt" -> "Debt owed"; default -> "Treasury"; };
    }
}

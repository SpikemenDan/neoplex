package dev.neoplex.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.bank.BankMenu;
import dev.neoplex.core.bank.BankService;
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
 * Player commands: /pp, /pp status, /bank, /trade, /price, /economy, /chart, /land price, /bounty.
 * Admin commands (permission level 2, so LuckPerms can grant them): /ppadmin ...
 * Text is plain English (Component.literal) because clients don't have this mod's language files.
 */
public final class Commands {

    /** The purse as one chat card, for players without Neoplex Core: every coin with a Take Out button. */
    static void showPurse(ServerPlayer p) {
        var coins = dev.neoplex.core.economy.Economies.coins();
        long[] n = dev.neoplex.core.economy.Purse.counts(p);
        net.minecraft.network.chat.MutableComponent line = Component.literal("Purse: ").withStyle(net.minecraft.ChatFormatting.GRAY)
                .append(Component.literal(dev.neoplex.core.economy.Economies.fmt(dev.neoplex.core.economy.Purse.value(p))).withStyle(net.minecraft.ChatFormatting.WHITE));
        int i = 0;
        for (String id : coins.keySet()) {
            long k = n[i++];
            String name = id.substring(id.indexOf(':') + 1);
            String nice = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            line.append(Component.literal("\n  " + nice + " x" + k).withStyle(k > 0 ? net.minecraft.ChatFormatting.WHITE : net.minecraft.ChatFormatting.DARK_GRAY));
            if (k > 0) line.append(Component.literal("  [Take Out]").withStyle(st -> st.withColor(0xFF8559)
                    .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/purse out " + name))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.literal("Move up to a stack into your inventory, for a chest, a shop or handing it over")))));
        }
        line.append(Component.literal("\n  [Put Loose Coins In]").withStyle(st -> st.withColor(0xFF8559)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/purse in"))));
        p.sendSystemMessage(line);
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();
        build(d, e);
        Gate.gateAll(d, e.getDispatcher());
        Gate.registerHostCommand(e.getDispatcher());
    }

    private static void build(CommandDispatcher<CommandSourceStack> d, RegisterCommandsEvent e) {

        d.register(literal("pp")
                .executes(Commands::info)
                // the Land page's border switch; games with Core 0.26.5+ handle it themselves, older ones land here
                .then(literal("borders").executes(c -> say(c, "Update Neoplex Core to switch the border glow on or off.")))
                .then(literal("status")
                        .then(literal("protected").executes(c -> requestStatus(c, Status.PROTECTED)))
                        .then(literal("rogue").executes(c -> requestStatus(c, Status.PLUNDERER)))
                        .then(literal("plunderer").executes(c -> requestStatus(c, Status.PLUNDERER)))
                        .then(literal("settler").executes(c -> requestStatus(c, Status.PROTECTED)))
                        .then(literal("drifter").executes(c -> requestStatus(c, Status.PLUNDERER)))));

        d.register(literal("update").requires(s -> s.hasPermission(2))
                .executes(c -> dev.neoplex.core.server.ServerUpdate.start(c.getSource(), dev.neoplex.core.rules.UpdateCountdown.DEFAULT_SECONDS))
                .then(literal("now").executes(c -> dev.neoplex.core.server.ServerUpdate.start(c.getSource(), 0)))
                .then(literal("cancel").executes(c -> dev.neoplex.core.server.ServerUpdate.cancel(c.getSource())))
                .then(literal("status").executes(c -> dev.neoplex.core.server.ServerUpdate.status(c.getSource())))
                .then(argument("seconds", IntegerArgumentType.integer(0, dev.neoplex.core.rules.UpdateCountdown.MAX_SECONDS))
                        .executes(c -> dev.neoplex.core.server.ServerUpdate.start(c.getSource(), IntegerArgumentType.getInteger(c, "seconds")))));


        d.register(literal("purse")
                .executes(c -> { showPurse(c.getSource().getPlayerOrException()); return 1; })
                .then(literal("in").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    dev.neoplex.core.economy.Purse.sweep(p);
                    p.displayClientMessage(Component.literal("Your loose coins are in your purse."), true);
                    return 1;
                }))
                .then(literal("out").then(argument("coin", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    String coin = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "coin");
                    String id = coin.contains(":") ? coin : "numismatics:" + coin;
                    if (!dev.neoplex.core.economy.Economies.coins().containsKey(id)) { c.getSource().sendFailure(Component.literal("That isn't a coin.")); return 0; }
                    int n = dev.neoplex.core.economy.Purse.takeOut(p, id, 64);
                    p.displayClientMessage(Component.literal(n > 0 ? "Took " + n + " out of your purse." : "You don't have any of those, or your inventory is full."), true);
                    return n;
                }))));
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
        d.register(chart);

        var access = literal("land"); // merged with the rest of /land below
        dev.neoplex.core.land.LandAccess.addTo(access);
        dev.neoplex.core.land.Lands.addTo(access);
        dev.neoplex.core.land.KeepLoaded.addTo(access);
        d.register(access);
        d.register(literal("land").then(literal("price").executes(Commands::landPrice))
                .then(dev.neoplex.core.land.Teams.command())
                .then(literal("outskirts")
                        .then(literal("allow").then(literal("government").executes(c -> outskirts(c, null, false, true)))
                                .then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).executes(c -> outskirts(c, "player", false, true))))
                        .then(literal("deny").then(literal("government").executes(c -> outskirts(c, null, false, false)))
                                .then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).executes(c -> outskirts(c, "player", false, false))))
                        .then(literal("government")
                                .then(literal("allow").then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).executes(c -> outskirts(c, "player", true, true))))
                                .then(literal("deny").then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).executes(c -> outskirts(c, "player", true, false))))))
                .then(literal("buy").then(argument("chunks", StringArgumentType.greedyString()).executes(c ->
                        say(c, dev.neoplex.core.land.Plots.buy(c.getSource().getPlayerOrException(), dev.neoplex.core.land.Plots.picked(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "chunks"), false))))))
                .then(literal("sell").then(argument("chunks", StringArgumentType.greedyString()).executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    var list = dev.neoplex.core.land.Plots.picked(p, StringArgumentType.getString(c, "chunks"), true);
                    return say(c, dev.neoplex.core.land.Plots.sellMany(p, list));
                })))
                .then(literal("name").then(argument("name", StringArgumentType.greedyString()).executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.land.LandNames.rename(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "name")));
                    return 1;
                })))
                .then(literal("teamcolor").then(argument("color", StringArgumentType.greedyString())
                        .suggests((c, sb) -> net.minecraft.commands.SharedSuggestionProvider.suggest(java.util.Arrays.stream(dev.neoplex.core.land.MapColors.NAMES).map(n -> n.replace(' ', '_')), sb))
                        .executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.land.MapColors.setTeam(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "color")));
                    return 1;
                })))
                .then(literal("color").then(argument("color", StringArgumentType.greedyString())
                        .suggests((c, sb) -> net.minecraft.commands.SharedSuggestionProvider.suggest(java.util.Arrays.stream(dev.neoplex.core.land.MapColors.NAMES).map(n -> n.replace(' ', '_')), sb))
                        .executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.land.MapColors.set(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "color")));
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
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(new String[]{"move", "search", "seize", "break", "all", "move+search", "search+seize"}, b))
                                        .then(argument("hours", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                                .then(argument("reason", StringArgumentType.greedyString()).executes(c -> warrantIssue(c, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "hours")))))
                                        .then(argument("reason", StringArgumentType.greedyString()).executes(c -> warrantIssue(c, Config.WARRANT_DEFAULT_HOURS.get()))))))
                .then(literal("unclaim").executes(c -> say(c, dev.neoplex.core.gov.Law.unclaimShip(c.getSource().getPlayerOrException()))))
                .then(literal("revoke").requires(s -> s.hasPermission(2) || (s.getPlayer() != null
                                && dev.neoplex.core.gov.Government.can(s.getServer(), s.getPlayer().getUUID(), dev.neoplex.core.gov.Role.Perm.COURT)))
                        .then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).executes(c -> {
                            var g = dev.neoplex.core.gov.PlayerArg.one(c);
                            return say(c, dev.neoplex.core.gov.Law.revoke(c.getSource().getServer(), c.getSource().getTextName(), g.getId(), g.getName()));
                        }))));

        d.register(literal("bounty").executes(c -> {
                    c.getSource().sendSystemMessage(BountyService.describe(c.getSource().getServer()));
                    for (String line : dev.neoplex.core.rules.PlacedBounties.describe(c.getSource().getServer())) c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(line));
                    return 1;
                })
                // Players place bounties paid up front from their bank (user 2026-12-23); the money is held until a kill claims it
                .then(literal("place").then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).then(argument("amount", com.mojang.brigadier.arguments.LongArgumentType.longArg(1)).executes(c -> {
                    var g = dev.neoplex.core.gov.PlayerArg.one(c);
                    c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(dev.neoplex.core.rules.PlacedBounties.placeByPlayer(c.getSource().getServer(),
                            c.getSource().getPlayerOrException(), g.getId(), g.getName(), com.mojang.brigadier.arguments.LongArgumentType.getLong(c, "amount"))));
                    return 1;
                }))))
                .then(literal("cancel").then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).executes(c -> {
                    c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(dev.neoplex.core.rules.PlacedBounties.cancel(c.getSource().getServer(),
                            c.getSource().getPlayerOrException().getUUID(), false, net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(c, "player").iterator().next().getId())));
                    return 1;
                }))));

        d.register(literal("ppadmin").requires(s -> s.hasPermission(2))
                .then(literal("mobs")
                        .executes(c -> say(c, dev.neoplex.core.rules.MobSpawnBalance.report(c.getSource().getServer())))
                        .then(literal("safezone")
                                .then(literal("on").executes(c -> {
                                    Config.SAFE_ZONE_HOSTILE_MOBS.set(true);
                                    Config.SPEC.save();
                                    dev.neoplex.core.land.LandAccess.applySafeZoneHostileMobs(c.getSource().getServer(), true);
                                    return say(c, "Hostile mobs in Safe Zones are now ON for all claims.");
                                }))
                                .then(literal("off").executes(c -> {
                                    Config.SAFE_ZONE_HOSTILE_MOBS.set(false);
                                    Config.SPEC.save();
                                    dev.neoplex.core.land.LandAccess.applySafeZoneHostileMobs(c.getSource().getServer(), false);
                                    return say(c, "Hostile mobs in Safe Zones are now OFF for all claims.");
                                }))))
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
                .then(literal("vintage").then(literal("age").then(argument("days", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1)).executes(c -> {
                    boolean ok = dev.neoplex.core.market.Vintage.ageHeld(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "days"));
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Aged the held cheese." : "Hold stamped cheese to age it."), false);
                    return ok ? 1 : 0;
                }))))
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

    /** Lets a player (or the government) buy land in your Outskirts, or the government's when you speak for it. */
    private static int outskirts(CommandContext<CommandSourceStack> c, String arg, boolean forGov, boolean yes) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        java.util.UUID id;
        String name;
        if (arg == null) { id = dev.neoplex.core.land.Outskirts.GOVERNMENT; name = "The government"; }
        else {
            var g = net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(c, arg).iterator().next();
            id = g.getId();
            name = g.getName();
        }
        c.getSource().sendSystemMessage(dev.neoplex.core.land.Outskirts.allow(p, id, name, forGov, yes));
        return 1;
    }

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(msg), false);
        return 1;
    }

    private static int warrantIssue(CommandContext<CommandSourceStack> c, int hours) throws CommandSyntaxException {
        var g = dev.neoplex.core.gov.PlayerArg.one(c);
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
        sb.append("\nBank: ").append(Economies.fmt(BankService.balance(server, p.getUUID())))
          .append("  Carried: ").append(Economies.fmt(eco.carried(p)));
        sb.append("\nZone: ").append(ZoneService.inSafeZone(p) ? "safe" : "Rogue Lands");
        src.sendSystemMessage(dev.neoplex.core.Theme.msg(sb.toString()));
        return 1;
    }

    private static int requestStatus(CommandContext<CommandSourceStack> c, Status s) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        c.getSource().sendSystemMessage(StatusService.request(c.getSource().getServer(), p, s));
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

    /** /ppadmin debt: sets how far below zero a bank is. 0 brings it up to 0; anything else also takes what's in it. */
    private static int setDebt(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        long amount = LongArgumentType.getLong(c, "amount");
        var server = c.getSource().getServer();
        PPData d = PPData.get(server);
        PlayerRecord r = d.player(p.getUUID());
        long was = BankService.balance(server, p.getUUID());
        r.debt = amount == 0 ? 0 : amount + Math.max(0, was); // what's in the bank goes to it, which leaves the bank at -amount
        r.vanishDebt = Math.min(r.vanishDebt, amount);
        d.setDirty();
        BankService.settle(server, p.getUUID());
        BankService.takeSettled(p.getUUID());
        long now = BankService.balance(server, p.getUUID());
        dev.neoplex.core.economy.Statement.add(server, p.getUUID(), now > was ? dev.neoplex.core.economy.Statement.Kind.ADMIN_ADDED : dev.neoplex.core.economy.Statement.Kind.ADMIN_TOOK, Math.abs(now - was));
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(p.getGameProfile().getName() + "'s bank is at " + Economies.fmt(now) + "."), true);
        return 1;
    }

    /** Government payment from the treasury into a bank. */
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
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Hold an item to chart its price, or open /economy and click an item."));
            return 0;
        }
        dev.neoplex.core.market.ChartMap.show(p, dev.neoplex.core.market.PriceBook.id(held), held.getItem().getDescription().getString(),
                dev.neoplex.core.market.ChartMap.Range.parse(range));
        return 1;
    }



}

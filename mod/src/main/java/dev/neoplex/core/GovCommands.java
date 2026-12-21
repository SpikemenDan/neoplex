package dev.neoplex.core;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Policy;
import dev.neoplex.core.gov.PriceIndex;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.rules.BountyService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;
import java.util.Collection;
import java.util.UUID;
import java.util.function.Predicate;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /gov (the government's own tools, by role), /handle (proposals and votes) and the admin role tools. */
public final class GovCommands {

    private static Predicate<CommandSourceStack> role(Role... roles) {
        return s -> s.hasPermission(2) || (s.getPlayer() != null && Government.has(s.getServer(), s.getPlayer().getUUID(), roles));
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(literal("gov").executes(GovCommands::roster)
                .then(literal("roster").executes(GovCommands::roster))
                .then(literal("index").executes(c -> say(c, PriceIndex.describe(c.getSource().getServer()))))
                .then(literal("hire").requires(role(Role.MINISTER, Role.PRESIDENT, Role.TREASURER, Role.SHERIFF))
                        .then(argument("player", GameProfileArgument.gameProfile()).executes(GovCommands::hire)))
                .then(literal("fire").requires(role(Role.MINISTER, Role.PRESIDENT, Role.TREASURER, Role.SHERIFF))
                        .then(argument("player", GameProfileArgument.gameProfile()).executes(GovCommands::fire)))
                .then(literal("treasury").requires(role(Role.TREASURER, Role.PRESIDENT, Role.ECONOMIST)).executes(MarketCommands::treasury))
                .then(literal("pay").requires(role(Role.TREASURER))
                        .then(argument("player", GameProfileArgument.gameProfile()).then(argument("amount", LongArgumentType.longArg(1))
                                .then(argument("reason", StringArgumentType.greedyString()).executes(GovCommands::pay)))))
                .then(literal("fine").requires(role(Role.SHERIFF, Role.JUSTICE))
                        .then(argument("player", GameProfileArgument.gameProfile()).then(argument("amount", LongArgumentType.longArg(1))
                                .then(argument("reason", StringArgumentType.greedyString()).executes(GovCommands::fine)))))
                .then(literal("bounty").requires(role(Role.SHERIFF))
                        .then(argument("player", EntityArgument.player()).executes(c -> {
                            ServerPlayer t = BountyService.start(c.getSource().getServer(), EntityArgument.getPlayer(c, "player"));
                            Warehouse.log(c.getSource().getServer(), "[gov] " + c.getSource().getTextName() + " set a bounty on " + (t == null ? "?" : t.getGameProfile().getName()));
                            return say(c, t == null ? "Couldn't start a bounty." : "Bounty set on " + t.getGameProfile().getName() + ".");
                        })))
                .then(literal("override").requires(role(Role.PRESIDENT))
                        .then(argument("id", IntegerArgumentType.integer(1)).then(argument("pass", BoolArgumentType.bool()).executes(c ->
                                say(c, Policy.force(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "id"), BoolArgumentType.getBool(c, "pass"),
                                        "President " + c.getSource().getTextName()))))))
                .then(MarketCommands.warehouseNode().requires(role(Role.MINISTER, Role.PRESIDENT)))
                .then(MarketCommands.counterNode().requires(role(Role.MINISTER, Role.PRESIDENT))));

        d.register(literal("handle").executes(c -> list(c, true))
                .then(literal("list").executes(c -> list(c, false)))
                .then(literal("settings").executes(GovCommands::settings))
                .then(literal("propose").requires(role(Role.ECONOMIST))
                        .then(argument("setting", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        java.util.stream.Stream.concat(Policy.settings().keySet().stream(), java.util.stream.Stream.of(Policy.STOP, Policy.RESUME, Policy.PRINT)), b))
                                .then(argument("value", StringArgumentType.greedyString()).executes(GovCommands::propose))))
                .then(literal("vote").then(argument("id", IntegerArgumentType.integer(1))
                        .then(literal("yes").executes(c -> vote(c, true)))
                        .then(literal("no").executes(c -> vote(c, false))))));

        d.register(literal("ppadmin").requires(s -> s.hasPermission(2))
                .then(literal("role")
                        .then(literal("set").then(argument("role", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Role.values()).map(r -> r.name().toLowerCase()), b))
                                .then(argument("player", GameProfileArgument.gameProfile()).executes(GovCommands::roleSet))))
                        .then(literal("clear").then(argument("player", GameProfileArgument.gameProfile()).executes(c -> {
                            GameProfile g = one(c);
                            boolean ok = Government.remove(c.getSource().getServer(), g.getId(), "removed by an admin");
                            return say(c, ok ? g.getName() + " no longer holds a role." : g.getName() + " holds no role.");
                        }))))
                .then(literal("handle").then(argument("id", IntegerArgumentType.integer(1)).then(argument("pass", BoolArgumentType.bool()).executes(c ->
                        say(c, Policy.force(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "id"), BoolArgumentType.getBool(c, "pass"),
                                "admin " + c.getSource().getTextName()))))))
                .then(literal("index").executes(c -> {
                    int n = PriceIndex.applyRecruits(c.getSource().getServer());
                    return say(c, PriceIndex.describe(c.getSource().getServer()) + " Recruits costs set: " + n + ".");
                })));
    }

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private static GameProfile one(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Collection<GameProfile> g = GameProfileArgument.getGameProfiles(c, "player");
        return g.iterator().next();
    }

    private static int roster(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        PPData d = PPData.get(server);
        StringBuilder b = new StringBuilder("Government:");
        for (Role r : Role.values()) {
            var ids = Government.holders(server, r);
            b.append("\n ").append(r.pretty).append(": ");
            b.append(ids.isEmpty() ? "vacant" : String.join(", ", ids.stream().map(u -> d.player(u).lastName).toList()));
        }
        if (!d.employees.isEmpty()) {
            b.append("\n Employees: ").append(String.join(", ", d.employees.keySet().stream().map(u -> d.player(u).lastName).toList()));
        }
        b.append("\n Wage ").append(Economies.fmt(Government.wageNow(server))).append(" per active hour.");
        return say(c, b.toString());
    }

    private static int roleSet(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Role r = Role.parse(StringArgumentType.getString(c, "role"));
        if (r == null) return say(c, "Unknown role. Roles: president, economist, treasurer, minister, sheriff, justice.");
        GameProfile g = one(c);
        PPData.get(c.getSource().getServer()).player(g.getId()).lastName = g.getName();
        String err = Government.assign(c.getSource().getServer(), r, g.getId(), g.getName());
        return say(c, err != null ? err : g.getName() + " is now " + r.pretty + ".");
    }

    private static int hire(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        GameProfile g = one(c);
        ServerPlayer boss = c.getSource().getPlayer();
        PPData.get(c.getSource().getServer()).player(g.getId()).lastName = g.getName();
        if (boss == null) { // console/admin
            PPData.get(c.getSource().getServer()).employees.put(g.getId(), "ADMIN");
            PPData.get(c.getSource().getServer()).setDirty();
            return say(c, g.getName() + " hired.");
        }
        String err = Government.hire(c.getSource().getServer(), boss.getUUID(), g.getId(), g.getName());
        return say(c, err != null ? err : g.getName() + " is now a government employee, paid " + Economies.fmt(Government.wageNow(c.getSource().getServer())) + " per active hour.");
    }

    private static int fire(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        GameProfile g = one(c);
        boolean ok = Government.fire(c.getSource().getServer(), g.getId());
        if (ok) Warehouse.log(c.getSource().getServer(), "[gov] " + c.getSource().getTextName() + " fired " + g.getName());
        return say(c, ok ? g.getName() + " is no longer employed." : g.getName() + " isn't an employee.");
    }

    private static int pay(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        GameProfile g = one(c);
        long n = LongArgumentType.getLong(c, "amount");
        String why = StringArgumentType.getString(c, "reason");
        long paid = Treasury.payOut(c.getSource().getServer(), Treasury.ADMIN_PAY, g.getId(), n);
        Warehouse.log(c.getSource().getServer(), "[gov] " + c.getSource().getTextName() + " paid " + g.getName() + " " + paid + ": " + why);
        return say(c, "Paid " + g.getName() + " " + Economies.fmt(paid) + " from the treasury" + (paid < n ? " (the treasury couldn't cover all of it)." : "."));
    }

    private static int fine(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        GameProfile g = one(c);
        long n = LongArgumentType.getLong(c, "amount");
        String why = StringArgumentType.getString(c, "reason");
        MinecraftServer server = c.getSource().getServer();
        ServerPlayer target = server.getPlayerList().getPlayer(g.getId());
        var ch = Payments.chargeWithDebt(server, g.getId(), target, n, Treasury.PENALTY);
        Warehouse.log(server, "[court] " + c.getSource().getTextName() + " fined " + g.getName() + " " + n + ": " + why);
        if (target != null) target.sendSystemMessage(Component.literal("You were fined " + Economies.fmt(n) + ": " + why + "."));
        return say(c, "Fined " + g.getName() + " " + Economies.fmt(n) + (ch.toDebt() > 0 ? " (" + Economies.fmt(ch.toDebt()) + " became debt)." : "."));
    }

    private static int list(CommandContext<CommandSourceStack> c, boolean openOnly) {
        var lines = Policy.list(c.getSource().getServer(), openOnly);
        return say(c, lines.isEmpty() ? (openOnly ? "No open proposals. /handle list shows past ones." : "No proposals yet.")
                : (openOnly ? "Open proposals:\n " : "Proposals:\n ") + String.join("\n ", lines));
    }

    private static int settings(CommandContext<CommandSourceStack> c) {
        StringBuilder b = new StringBuilder("Settings the Economist can propose:");
        Policy.settings().forEach((k, v) -> b.append(' ').append(k).append('=').append(v.get()).append(','));
        b.append(" plus stopBuying <item>, resumeBuying <item>, printMoney <amount>.");
        return say(c, b.toString());
    }

    private static int propose(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String setting = StringArgumentType.getString(c, "setting"), value = StringArgumentType.getString(c, "value").trim();
        String err = Policy.validate(setting, value);
        if (err != null) return say(c, err);
        Policy.propose(c.getSource().getServer(), p.getUUID(), p.getGameProfile().getName(), setting, value);
        return 1;
    }

    private static int vote(CommandContext<CommandSourceStack> c, boolean yes) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        return say(c, Policy.vote(c.getSource().getServer(), p.getUUID(), IntegerArgumentType.getInteger(c, "id"), yes));
    }

    private GovCommands() {}
}

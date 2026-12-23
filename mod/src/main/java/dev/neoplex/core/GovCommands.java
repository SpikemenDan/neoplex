package dev.neoplex.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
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
import dev.neoplex.core.gov.Services;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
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

    private static Predicate<CommandSourceStack> hirer() {
        return s -> s.hasPermission(2) || (s.getPlayer() != null && Government.canHire(Government.roleOf(s.getServer(), s.getPlayer().getUUID())));
    }

    private static String offenses() {
        var list = Config.OFFENSES.get();
        if (list.isEmpty()) return "No standard offenses are set.";
        StringBuilder b = new StringBuilder("Standard offenses:");
        for (String o : list) {
            int i = o.indexOf('=');
            if (i <= 0) { b.append("\n ").append(o); continue; }
            String[] fine = o.substring(i + 1).split("\\|", 2);
            b.append("\n ").append(o.substring(0, i).trim()).append(": ").append(Economies.fmt(parseLong(fine[0])))
                    .append(fine.length > 1 ? ", and " + fine[1].trim() : "");
        }
        return b.toString();
    }

    private static long parseLong(String s) {
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return 0; }
    }

    /** A justice charges a player with a standard offense: its fine, logged like /gov fine. */
    private static int charge(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        GameProfile g = one(c);
        String want = StringArgumentType.getString(c, "offense").trim();
        for (String o : Config.OFFENSES.get()) {
            int i = o.indexOf('=');
            if (i <= 0 || !o.substring(0, i).trim().equalsIgnoreCase(want)) continue;
            String name = o.substring(0, i).trim();
            String[] fine = o.substring(i + 1).split("\\|", 2);
            PPData d = PPData.get(c.getSource().getServer());
            CompoundTag conv = d.extra.getCompound("convictions");
            String key = g.getId() + "|" + name.toLowerCase(java.util.Locale.ROOT);
            int before = conv.getInt(key);
            long amount = Math.round(parseLong(fine[0]) * Math.pow(Config.REPEAT_OFFENSE_MULTIPLIER.get(), before));
            conv.putInt(key, before + 1);
            d.extra.put("convictions", conv);
            d.setDirty();
            String why = name + (before > 0 ? " (repeat offense #" + (before + 1) + ")" : "") + (fine.length > 1 ? "; must also " + fine[1].trim() : "");
            return fineWith(c, g, amount, why);
        }
        return say(c, "No standard offense called " + want + ". See /gov offenses.");
    }

    private static Predicate<CommandSourceStack> perm(Role.Perm p) {
        return s -> s.hasPermission(2) || (s.getPlayer() != null && Government.can(s.getServer(), s.getPlayer().getUUID(), p));
    }

    private static Predicate<CommandSourceStack> role(Role... roles) {
        return s -> s.hasPermission(2) || (s.getPlayer() != null && Government.has(s.getServer(), s.getPlayer().getUUID(), roles));
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(literal("gov").executes(GovCommands::roster)
                .then(literal("roster").executes(GovCommands::roster))
                .then(literal("index").executes(c -> say(c, PriceIndex.describe(c.getSource().getServer()))))
                .then(literal("payroll").requires(hirer()).executes(c -> say(c, Government.payrollList(c.getSource().getServer(), c.getSource().getPlayer())))
                        .then(argument("player", GameProfileArgument.gameProfile()).executes(c ->
                                say(c, Government.payroll(c.getSource().getServer(), c.getSource().getPlayer(), one(c).getId())))))
                .then(literal("hire").requires(hirer())
                        .then(argument("player", GameProfileArgument.gameProfile()).executes(GovCommands::hire)))
                .then(literal("fire").requires(hirer())
                        .then(argument("player", GameProfileArgument.gameProfile()).executes(GovCommands::fire)))
                .then(literal("treasury").requires(perm(Role.Perm.TREASURY)).executes(MarketCommands::treasury))
                .then(literal("pay").requires(perm(Role.Perm.PAY))
                        .then(argument("player", GameProfileArgument.gameProfile()).then(argument("amount", LongArgumentType.longArg(1))
                                .then(argument("reason", StringArgumentType.greedyString()).executes(GovCommands::pay)))))
                .then(literal("offenses").executes(c -> say(c, offenses())))
                .then(literal("roles").executes(c -> say(c, rolesInfo(c.getSource().getServer()))))
                .then(literal("charge").requires(perm(Role.Perm.COURT))
                        .then(argument("player", GameProfileArgument.gameProfile()).then(argument("offense", StringArgumentType.greedyString())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Config.OFFENSES.get().stream().map(o -> o.contains("=") ? o.substring(0, o.indexOf('=')).trim() : o).toList(), b))
                                .executes(GovCommands::charge))))
                .then(literal("reverse").requires(perm(Role.Perm.COURT))
                        .then(argument("id", IntegerArgumentType.integer(1)).executes(c ->
                                say(c, Policy.reverse(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "id"), "Justice " + c.getSource().getTextName())))))
                .then(literal("fine").requires(perm(Role.Perm.COURT))
                        .then(argument("player", GameProfileArgument.gameProfile()).then(argument("amount", LongArgumentType.longArg(1))
                                .then(argument("reason", StringArgumentType.greedyString()).executes(GovCommands::fine)))))
                .then(literal("bounty").requires(perm(Role.Perm.ENFORCE))
                        .then(literal("pause").then(argument("hours", IntegerArgumentType.integer(1, 720)).executes(c ->
                                say(c, BountyService.pause(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "hours"), c.getSource().getTextName())))))
                        .then(literal("resume").executes(c -> say(c, BountyService.pause(c.getSource().getServer(), 0, c.getSource().getTextName()))))
                        .then(argument("player", EntityArgument.player()).executes(c -> {
                            ServerPlayer t = BountyService.start(c.getSource().getServer(), EntityArgument.getPlayer(c, "player"));
                            Warehouse.log(c.getSource().getServer(), "[gov] " + c.getSource().getTextName() + " set a bounty on " + (t == null ? "?" : t.getGameProfile().getName()));
                            return say(c, t == null ? "Couldn't start a bounty." : "Bounty set on " + t.getGameProfile().getName() + ".");
                        })))
                .then(literal("warrant").requires(perm(Role.Perm.LAND_WARRANTS))
                        .then(argument("player", EntityArgument.player()).then(literal("land")
                                .then(argument("chunks", IntegerArgumentType.integer(0)).executes(Commands::grantLandWarrant)))))
                .then(literal("override").requires(role(Role.PRESIDENT))
                        .then(argument("id", IntegerArgumentType.integer(1)).then(argument("pass", BoolArgumentType.bool()).executes(c ->
                                say(c, Policy.force(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "id"), BoolArgumentType.getBool(c, "pass"),
                                        "President " + c.getSource().getTextName()))))))
                .then(literal("tax").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    return say(c, String.format(java.util.Locale.ROOT, "Farm tax so far today: %.2f " + Config.CURRENCY_NAME.get() + ". Billed once a day; crops and animal products %.0f%%, mob drops %.0f%% of base value.",
                            dev.neoplex.core.gov.FarmTax.due(c.getSource().getServer(), p.getUUID()), Config.TAX_CROPS.get() * 100, Config.TAX_MOBS.get() * 100));
                }))
                .then(literal("service").requires(perm(Role.Perm.SERVICES))
                        .then(literal("add").then(argument("name", StringArgumentType.word()).then(argument("type", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{Services.TRAIN, Services.ROAD, Services.SERVICE, Services.IMPOUND}, b))
                                .then(argument("from", BlockPosArgument.blockPos()).then(argument("to", BlockPosArgument.blockPos()).executes(GovCommands::serviceAdd))))))
                        .then(literal("rule").then(argument("name", StringArgumentType.word()).then(argument("status", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"protected", "rogue"}, b))
                                .then(argument("rule", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{Services.FREE, Services.PAY, Services.BANNED}, b))
                                        .executes(GovCommands::serviceRule)))))
                        .then(literal("fee").then(argument("name", StringArgumentType.word()).then(argument("amount", LongArgumentType.longArg(-1))
                                .executes(c -> serviceEdit(c, t -> t.putLong("fee", LongArgumentType.getLong(c, "amount")))))))
                        .then(literal("remove").then(argument("name", StringArgumentType.word()).executes(c -> {
                            boolean ok = PPData.get(c.getSource().getServer()).services.remove(StringArgumentType.getString(c, "name")) != null;
                            PPData.get(c.getSource().getServer()).setDirty();
                            return say(c, ok ? "Service area removed." : "No such service area.");
                        })))
                        .then(literal("list").executes(c -> {
                            var all = PPData.get(c.getSource().getServer()).services.values();
                            return say(c, all.isEmpty() ? "No service areas." : "Service areas:\n " + String.join("\n ", all.stream().map(Services::describe).toList()));
                        })))
                .then(MarketCommands.warehouseNode().requires(perm(Role.Perm.WAREHOUSE)))
                .then(MarketCommands.counterNode().requires(perm(Role.Perm.WAREHOUSE)))
                .then(MarketCommands.bankNode().requires(perm(Role.Perm.BANK))));

        d.register(literal("handle").executes(c -> list(c, true))
                .then(literal("list").executes(c -> list(c, false)))
                .then(literal("settings").executes(GovCommands::settings))
                .then(literal("propose").requires(perm(Role.Perm.PROPOSE))
                        .then(argument("setting", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        java.util.stream.Stream.concat(Policy.settings().keySet().stream(), Policy.ACTIONS.stream()), b))
                                .then(argument("value", StringArgumentType.greedyString()).executes(GovCommands::propose))))
                .then(literal("vote").then(argument("id", IntegerArgumentType.integer(1))
                        .then(literal("yes").executes(c -> vote(c, true)))
                        .then(literal("no").executes(c -> vote(c, false))))));

        d.register(literal("ppadmin").requires(s -> s.hasPermission(2))
                .then(literal("role")
                        .then(literal("list").executes(c -> say(c, rolesInfo(c.getSource().getServer()))))
                        .then(literal("create").then(argument("id", StringArgumentType.word())
                                .then(argument("seats", IntegerArgumentType.integer(1, 50)).then(argument("termDays", IntegerArgumentType.integer(1, 365))
                                .then(argument("wage", LongArgumentType.longArg(0)).then(argument("powers", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(java.util.stream.Stream.of("none"), Arrays.stream(Role.Perm.values()).map(p -> p.id)), b))
                                .then(argument("name", StringArgumentType.greedyString()).executes(GovCommands::roleCreate))))))))
                        .then(literal("edit").then(argument("id", StringArgumentType.word())
                                .then(argument("field", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.List.of("name", "seats", "termDays", "wage", "powers", "duties"), b))
                                .then(argument("value", StringArgumentType.greedyString()).executes(GovCommands::roleEdit)))))
                        .then(literal("delete").then(argument("id", StringArgumentType.word()).executes(c -> {
                            String r = Government.deleteRole(c.getSource().getServer(), StringArgumentType.getString(c, "id"));
                            PPData.get(c.getSource().getServer()).setDirty();
                            return say(c, r);
                        })))
                        .then(literal("set").then(argument("role", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Role.values().stream().map(r -> r.name().toLowerCase()), b))
                                .then(argument("player", GameProfileArgument.gameProfile()).executes(GovCommands::roleSet))))
                        .then(literal("clear").then(argument("player", GameProfileArgument.gameProfile()).executes(c -> {
                            GameProfile g = one(c);
                            boolean ok = Government.remove(c.getSource().getServer(), g.getId(), "removed by an admin");
                            return say(c, ok ? g.getName() + " no longer holds a role." : g.getName() + " holds no role.");
                        }))))
                .then(literal("handle").then(argument("id", IntegerArgumentType.integer(1)).then(argument("pass", BoolArgumentType.bool()).executes(c ->
                        say(c, Policy.force(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "id"), BoolArgumentType.getBool(c, "pass"),
                                "admin " + c.getSource().getTextName()))))))
                .then(literal("tax").then(literal("bill").executes(c ->
                        say(c, "Billed " + Economies.fmt(dev.neoplex.core.gov.FarmTax.bill(c.getSource().getServer())) + " of farm tax."))))
                .then(literal("index").executes(c -> {
                    int n = PriceIndex.applyRecruits(c.getSource().getServer());
                    return say(c, PriceIndex.describe(c.getSource().getServer()) + " Recruits costs set: " + n + ".");
                })));
    }

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(msg), false);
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
            b.append(ids.isEmpty() ? "vacant" : String.join(", ", ids.stream().map(u -> {
                Long left = Government.termDaysLeft(server, u);
                return d.player(u).lastName + (left == null ? "" : left < 0 ? " (term over)" : " (" + left + "d left)");
            }).toList()));
        }
        if (!d.employees.isEmpty()) {
            b.append("\n Employees: ").append(String.join(", ", d.employees.keySet().stream().map(u -> d.player(u).lastName).toList()));
        }
        b.append("\n Employee wage ").append(Economies.fmt(Government.wageNow(server))).append(" per active hour, paid by whoever hired them.");
        return say(c, b.toString());
    }

    static String rolesInfo(MinecraftServer server) {
        StringBuilder b = new StringBuilder("Government roles:");
        for (Role r : Role.values()) {
            b.append("\n ").append(r.pretty).append(" (").append(r.name().toLowerCase()).append(r.custom ? ", custom" : "").append("): ")
                    .append(Government.seats(r)).append(" seat(s), ").append(r.custom ? r.customTermDays : Government.termDays(PPData.get(server), r, System.currentTimeMillis()))
                    .append("-day terms, pay ").append(Economies.fmt(Government.roleWage(server, r))).append(" an hour. Powers: ")
                    .append(r.permList()).append(Government.canHire(r) && !r.can(Role.Perm.HIRE) ? ", hire" : "");
        }
        b.append("\n Powers you can give a custom role: ").append(String.join(", ", Arrays.stream(Role.Perm.values()).map(p -> p.id).toList()))
                .append(". The President's override and money printing can't be given.");
        return b.toString();
    }

    private static java.util.Set<Role.Perm> parsePerms(String s, StringBuilder bad) {
        java.util.Set<Role.Perm> out = java.util.EnumSet.noneOf(Role.Perm.class);
        if (s.equalsIgnoreCase("none")) return out;
        for (String x : s.split("[,+]")) {
            if (x.isBlank()) continue;
            Role.Perm p = Role.Perm.parse(x);
            if (p == null) bad.append(bad.isEmpty() ? "" : ", ").append(x.trim()); else out.add(p);
        }
        return out;
    }

    /** Court and enforce together let one person issue warrants and carry them out: allowed, but the admin is warned. */
    private static String bothWarning(java.util.Set<Role.Perm> perms) {
        return perms.contains(Role.Perm.COURT) && perms.contains(Role.Perm.ENFORCE)
                ? " Warning: this role has both court and enforce, so one person can issue a warrant and carry it out. Usually keep them on separate roles." : "";
    }

    private static int roleCreate(CommandContext<CommandSourceStack> c) {
        StringBuilder bad = new StringBuilder();
        var perms = parsePerms(StringArgumentType.getString(c, "powers"), bad);
        if (!bad.isEmpty()) return say(c, "Unknown power(s): " + bad + ". See /ppadmin role list.");
        String id = StringArgumentType.getString(c, "id"), name = StringArgumentType.getString(c, "name");
        String err = Role.create(id, name, IntegerArgumentType.getInteger(c, "seats"), IntegerArgumentType.getInteger(c, "termDays"),
                LongArgumentType.getLong(c, "wage"), perms);
        if (err != null) return say(c, err);
        MinecraftServer server = c.getSource().getServer();
        PPData.get(server).setDirty();
        Warehouse.log(server, "[gov] role created: " + name + " (" + Role.keyFor(id) + ") powers " + Role.parse(id).permList());
        return say(c, "Created " + name + ". Assign it with /ppadmin role set " + Role.keyFor(id).toLowerCase() + " <player>." + bothWarning(perms));
    }

    private static int roleEdit(CommandContext<CommandSourceStack> c) {
        Role r = Role.parse(StringArgumentType.getString(c, "id"));
        if (r == null) return say(c, "No such role.");
        String f = StringArgumentType.getString(c, "field"), v = StringArgumentType.getString(c, "value").trim();
        try {
            switch (f.toLowerCase()) {
                case "name" -> r.pretty = v;
                case "duties" -> r.duties = v;
                case "seats", "termdays", "wage", "powers" -> {
                    if (!r.custom) return say(c, "Seats, terms and pay of built-in roles are in the config (roleSeats, termDays, roleWages). Their powers are fixed.");
                    switch (f.toLowerCase()) {
                        case "seats" -> r.customSeats = Math.max(1, Integer.parseInt(v));
                        case "termdays" -> r.customTermDays = Math.max(1, Integer.parseInt(v));
                        case "wage" -> r.customWage = Math.max(0, Long.parseLong(v));
                        default -> {
                            StringBuilder bad = new StringBuilder();
                            var perms = parsePerms(v, bad);
                            if (!bad.isEmpty()) return say(c, "Unknown power(s): " + bad + ".");
                            r.perms.clear();
                            r.perms.addAll(perms);
                        }
                    }
                }
                default -> { return say(c, "Fields: name, duties, seats, termDays, wage, powers."); }
            }
        } catch (NumberFormatException e) {
            return say(c, "That needs a whole number.");
        }
        PPData.get(c.getSource().getServer()).setDirty();
        Warehouse.log(c.getSource().getServer(), "[gov] role " + r.name() + " " + f + " set to " + v);
        return say(c, r.pretty + ": " + f + " set to " + v + "." + bothWarning(r.perms));
    }

    private static int roleSet(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Role r = Role.parse(StringArgumentType.getString(c, "role"));
        if (r == null) return say(c, "Unknown role. Roles: " + String.join(", ", Role.values().stream().map(x -> x.name().toLowerCase()).toList()) + ".");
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
        MinecraftServer server = c.getSource().getServer();
        ServerPlayer payer = c.getSource().getPlayer();
        PPData d = PPData.get(server);
        if (payer != null && !payer.hasPermissions(2)) {
            if (payer.getUUID().equals(g.getId())) return say(c, "You can't pay yourself from the treasury.");
            long today = java.time.LocalDate.now().toEpochDay();
            if (d.extra.getLong("govPayDay") != today) { d.extra.putLong("govPayDay", today); d.extra.putLong("govPaidToday", 0); }
            long limit = Config.GOV_PAY_DAILY_LIMIT.get();
            long used = d.extra.getLong("govPaidToday");
            if (limit > 0 && used + n > limit)
                return say(c, "That's over today's limit for treasury payments: " + Economies.fmt(Math.max(0, limit - used)) + " left today.");
        }
        long paid = Treasury.payOut(server, Treasury.ADMIN_PAY, g.getId(), n);
        if (payer != null && !payer.hasPermissions(2)) { d.extra.putLong("govPaidToday", d.extra.getLong("govPaidToday") + paid); d.setDirty(); }
        if (paid > 0) Government.announce(server, c.getSource().getTextName() + " paid " + g.getName() + " " + Economies.fmt(paid) + " from the treasury: " + why);
        Warehouse.log(c.getSource().getServer(), "[gov] " + c.getSource().getTextName() + " paid " + g.getName() + " " + paid + ": " + why);
        return say(c, "Paid " + g.getName() + " " + Economies.fmt(paid) + " from the treasury" + (paid < n ? " (the treasury couldn't cover all of it)." : "."));
    }

    private static int fine(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return fineWith(c, one(c), LongArgumentType.getLong(c, "amount"), StringArgumentType.getString(c, "reason"));
    }

    private static int fineWith(CommandContext<CommandSourceStack> c, GameProfile g, long n, String why) {
        MinecraftServer server = c.getSource().getServer();
        ServerPlayer target = server.getPlayerList().getPlayer(g.getId());
        var ch = Payments.chargeWithDebt(server, g.getId(), target, n, Treasury.PENALTY);
        if (ch.toDebt() > 0) dev.neoplex.core.rules.StatusService.startDebtCountdown(server, g.getId(), "a court fine");
        Warehouse.log(server, "[court] " + c.getSource().getTextName() + " fined " + g.getName() + " " + n + ": " + why);
        if (target != null) target.sendSystemMessage(dev.neoplex.core.Theme.msg("You were fined " + Economies.fmt(n) + ": " + why + "."));
        return say(c, "Fined " + g.getName() + " " + Economies.fmt(n) + (ch.toDebt() > 0 ? " (" + Economies.fmt(ch.toDebt()) + " became debt)." : "."));
    }

    private static int serviceAdd(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        String name = StringArgumentType.getString(c, "name"), type = StringArgumentType.getString(c, "type");
        if (!type.equals(Services.TRAIN) && !type.equals(Services.ROAD) && !type.equals(Services.SERVICE) && !type.equals(Services.IMPOUND))
            return say(c, "Type must be train, road, service or impound.");
        BlockPos from = BlockPosArgument.getLoadedBlockPos(c, "from"), to = BlockPosArgument.getLoadedBlockPos(c, "to");
        if (type.equals(Services.IMPOUND)) { // impound lots only on government land, so nobody's dock can be turned into one
            var lvl = c.getSource().getLevel();
            for (int x = Math.min(from.getX(), to.getX()); x <= Math.max(from.getX(), to.getX()); x += 16)
                for (int z = Math.min(from.getZ(), to.getZ()); z <= Math.max(from.getZ(), to.getZ()); z += 16)
                    if (!dev.neoplex.core.opac.Opac.isGovernmentLand(lvl, new BlockPos(x, from.getY(), z)))
                        return say(c, "An impound lot has to be entirely on government land.");
            if (!dev.neoplex.core.opac.Opac.isGovernmentLand(lvl, to)) return say(c, "An impound lot has to be entirely on government land.");
        }
        var t = Services.create(name, type, c.getSource().getLevel(), from, to);
        PPData d = PPData.get(c.getSource().getServer());
        d.services.put(name, t);
        d.setDirty();
        Warehouse.log(c.getSource().getServer(), "[gov] " + c.getSource().getTextName() + " added service area " + Services.describe(t));
        return say(c, "Service area added: " + Services.describe(t) + ". Fees only apply where it's inside a safe zone.");
    }

    private static int serviceRule(CommandContext<CommandSourceStack> c) {
        String rule = StringArgumentType.getString(c, "rule");
        String st = StringArgumentType.getString(c, "status");
        if (st.equals("rogue")) st = "plunderer"; // saved key stays "plunderer"
        if (!st.equals("protected") && !st.equals("plunderer")) return say(c, "Status must be protected or rogue.");
        final String key = st;
        if (!rule.equals(Services.FREE) && !rule.equals(Services.PAY) && !rule.equals(Services.BANNED)) return say(c, "Rule must be free, pay or banned.");
        return serviceEdit(c, t -> t.putString(key, rule));
    }

    private static int serviceEdit(CommandContext<CommandSourceStack> c, java.util.function.Consumer<net.minecraft.nbt.CompoundTag> edit) {
        PPData d = PPData.get(c.getSource().getServer());
        var t = d.services.get(StringArgumentType.getString(c, "name"));
        if (t == null) return say(c, "No such service area.");
        edit.accept(t);
        d.setDirty();
        Warehouse.log(c.getSource().getServer(), "[gov] " + c.getSource().getTextName() + " changed service area " + Services.describe(t));
        return say(c, Services.describe(t));
    }

    private static int list(CommandContext<CommandSourceStack> c, boolean openOnly) {
        var lines = Policy.list(c.getSource().getServer(), openOnly);
        return say(c, lines.isEmpty() ? (openOnly ? "No open proposals. /handle list shows past ones." : "No proposals yet.")
                : (openOnly ? "Open proposals:\n " : "Proposals:\n ") + String.join("\n ", lines));
    }

    private static int settings(CommandContext<CommandSourceStack> c) {
        StringBuilder b = new StringBuilder("Settings the Economist can propose:");
        Policy.settings().forEach((k, v) -> b.append(' ').append(k).append('=').append(v.get()).append(','));
        b.append(" plus stopBuying <item>, resumeBuying <item>, printMoney <amount>, targetPrice <item> <price|auto>, targetSupply <item> <amount|auto>.");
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

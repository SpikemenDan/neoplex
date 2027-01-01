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
import java.util.UUID;
import java.util.function.Predicate;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /gov (the government's own tools, by role), /handle (proposals and votes) and the admin role tools. */
public final class GovCommands {

    private static Predicate<CommandSourceStack> hirer() {
        return s -> s.hasPermission(2) || (s.getPlayer() != null && Government.canHire(Government.roleOf(s.getServer(), s.getPlayer().getUUID())));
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
                                say(c, Government.payroll(c.getSource().getServer(), c.getSource().getPlayer(), one(c).getId(), Long.MAX_VALUE)))
                                // the menu says how much it asked about, so hours worked since aren't paid unseen
                                .then(argument("amount", LongArgumentType.longArg(1)).executes(c ->
                                        say(c, Government.payroll(c.getSource().getServer(), c.getSource().getPlayer(), one(c).getId(), LongArgumentType.getLong(c, "amount")))))))
                .then(literal("hire").requires(hirer())
                        .then(argument("player", GameProfileArgument.gameProfile()).executes(GovCommands::hire)))
                .then(literal("fire").requires(hirer())
                        .then(argument("player", GameProfileArgument.gameProfile()).executes(GovCommands::fire)))
                .then(literal("treasury").requires(perm(Role.Perm.TREASURY)).executes(MarketCommands::treasury))
                // Officials can never take money out of the treasury (user 2026-12-23); anyone can give to it.
                .then(literal("donate").then(argument("amount", LongArgumentType.longArg(1)).executes(GovCommands::donate)))
                .then(literal("land").requires(perm(Role.Perm.LAND_WARRANTS))
                        .then(literal("price").executes(c -> say(c, dev.neoplex.core.land.GovLand.quote(c.getSource().getPlayerOrException()).getString())))
                        // alone: the chunk you stand in. From the menu: the most it may cost, then "x,z ..." or "menu" for what's picked on the Land map
                        .then(literal("buy").executes(c -> say(c, dev.neoplex.core.land.GovLand.buy(c.getSource().getPlayerOrException(), "", Long.MAX_VALUE).getString()))
                                .then(argument("total", LongArgumentType.longArg(0)).then(argument("chunks", StringArgumentType.greedyString()).executes(c -> say(c, dev.neoplex.core.land.GovLand.buy(
                                        c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "chunks"), LongArgumentType.getLong(c, "total")).getString())))))
                        .then(literal("sell").executes(c -> say(c, dev.neoplex.core.land.GovLand.sell(c.getSource().getPlayerOrException(), "").getString()))
                                .then(argument("chunks", StringArgumentType.greedyString()).executes(c -> say(c, dev.neoplex.core.land.GovLand.sell(
                                        c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "chunks")).getString())))))
                .then(literal("roles").executes(c -> say(c, rolesInfo(c.getSource().getServer()))))
                .then(literal("fine").requires(perm(Role.Perm.COURT))
                        .then(argument("player", GameProfileArgument.gameProfile()).then(argument("amount", LongArgumentType.longArg(1))
                                .then(argument("reason", StringArgumentType.greedyString()).executes(GovCommands::fine)))))
                .then(literal("bounty").requires(perm(Role.Perm.ENFORCE))
                        .then(literal("pause").then(argument("hours", IntegerArgumentType.integer(1, 720)).executes(c ->
                                say(c, BountyService.pause(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "hours"), c.getSource().getTextName())))))
                        .then(literal("resume").executes(c -> say(c, BountyService.pause(c.getSource().getServer(), 0, c.getSource().getTextName()))))
                        .then(literal("cancel").then(argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile()).executes(c -> say(c,
                                dev.neoplex.core.rules.PlacedBounties.cancel(c.getSource().getServer(), null, true, net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(c, "player").iterator().next().getId())))))
                        .then(argument("player", EntityArgument.player()).then(argument("amount", com.mojang.brigadier.arguments.LongArgumentType.longArg(1)).executes(c -> say(c,
                                dev.neoplex.core.rules.PlacedBounties.placeByGovernment(c.getSource().getServer(), c.getSource().getTextName(),
                                        c.getSource().getPlayerOrException().getUUID(), EntityArgument.getPlayer(c, "player"),
                                        com.mojang.brigadier.arguments.LongArgumentType.getLong(c, "amount"))))))
                        )
                .then(literal("warrant").requires(perm(Role.Perm.LAND_WARRANTS))
                        .then(argument("player", EntityArgument.player()).then(literal("land")
                                .then(argument("chunks", IntegerArgumentType.integer(0)).executes(Commands::grantLandWarrant)))
                                // Nether and End claim warrants are the government's choice too (user 2026-12-23)
                                .then(argument("dimension", net.minecraft.commands.arguments.DimensionArgument.dimension())
                                        .then(argument("chunks", IntegerArgumentType.integer(0)).executes(Commands::grantWarrant)))))
                .then(literal("tax").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    return say(c, String.format(java.util.Locale.ROOT, "Farm tax taken from your land today: %d item(s), straight into the government's market vaults. Crops %.0f%%, mob drops %.0f%%. It keeps the courts, roads and market running.",
                            dev.neoplex.core.gov.FarmTax.takenToday(c.getSource().getServer(), p.getUUID()), Config.TAX_CROPS.get() * 100, Config.TAX_MOBS.get() * 100));
                }))
                .then(MarketCommands.warehouseNode().requires(perm(Role.Perm.WAREHOUSE)))
                .then(MarketCommands.counterNode().requires(perm(Role.Perm.WAREHOUSE)))
                .then(MarketCommands.bankNode().requires(perm(Role.Perm.BANK)))
                .then(buildingNode()));

        // Settings change only with an economy warrant from a justice (user 2026-12-23); votes happen outside the game.
        d.register(literal("handle").executes(c -> list(c, true))
                .then(literal("list").executes(c -> list(c, false)))
                .then(literal("settings").executes(GovCommands::settings))
                .then(literal("issue").requires(perm(Role.Perm.COURT))
                        .then(argument("player", GameProfileArgument.gameProfile()).then(argument("setting", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        java.util.stream.Stream.concat(Policy.settings().keySet().stream(), Policy.ACTIONS.stream()), b))
                                .then(argument("value", StringArgumentType.greedyString()).executes(c -> {
                                    GameProfile g = one(c);
                                    return say(c, Policy.issue(c.getSource().getServer(), c.getSource().getTextName(), g.getId(), g.getName(),
                                            StringArgumentType.getString(c, "setting"), StringArgumentType.getString(c, "value").trim(), "court order"));
                                })))))
                .then(literal("use").then(argument("id", IntegerArgumentType.integer(1)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    return say(c, Policy.use(c.getSource().getServer(), p.getUUID(), p.getGameProfile().getName(), IntegerArgumentType.getInteger(c, "id")));
                })))
                .then(literal("revoke").requires(perm(Role.Perm.COURT)).then(argument("id", IntegerArgumentType.integer(1)).executes(c ->
                        say(c, Policy.revoke(c.getSource().getServer(), c.getSource().getTextName(), IntegerArgumentType.getInteger(c, "id")))))));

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
                .then(literal("econday").executes(c -> say(c, dev.neoplex.core.market.EconomyDaily.newDay(c.getSource().getServer(), dev.neoplex.core.market.PriceHistory.dayNow()))))
                .then(literal("index").executes(c -> {
                    int n = PriceIndex.applyRecruits(c.getSource().getServer());
                    return say(c, PriceIndex.describe(c.getSource().getServer()) + " Recruits costs set: " + n + ".");
                })));
    }

    /** /gov building: government buildings, mostly used from the Neoplex menu. Each action checks its own power. */
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> buildingNode() {
        return literal("building")
                .then(literal("new").then(argument("kind", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.neoplex.core.building.Buildings.KINDS, b))
                        .executes(c -> say(c, dev.neoplex.core.building.Buildings.create(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "kind"))))))
                .then(literal("newbox").then(argument("kind", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.neoplex.core.building.Buildings.KINDS, b))
                        .executes(c -> {
                            String err = dev.neoplex.core.building.StorageMarker.startNewPlot(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "kind"));
                            return err == null ? 1 : say(c, err);
                        })))
                .then(argument("id", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.neoplex.core.building.Buildings.ids(c.getSource().getServer()), b))
                        .then(literal("resize").executes(c -> {
                            String err = dev.neoplex.core.building.StorageMarker.startResizePlot(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id"));
                            return err == null ? 1 : say(c, err);
                        }))
                        .then(literal("showplot").executes(c -> {
                            var p = c.getSource().getPlayerOrException();
                            String id = StringArgumentType.getString(c, "id");
                            if (!dev.neoplex.core.building.Buildings.canRun(p.getServer(), p.getUUID(), id)) return say(c, "Only its manager or an official can view the plot.");
                            dev.neoplex.core.building.StorageMarker.showPlot(p, id);
                            p.displayClientMessage(net.minecraft.network.chat.Component.literal("Showing the building plot for 30 seconds"), true);
                            return 1;
                        }))
                        .then(literal("name").then(argument("name", StringArgumentType.greedyString())
                                .executes(c -> say(c, dev.neoplex.core.building.Buildings.rename(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "name"))))))
                        .then(literal("link").executes(c -> {
                            var p = c.getSource().getPlayerOrException();
                            String id = StringArgumentType.getString(c, "id");
                            if (!dev.neoplex.core.building.Buildings.canRun(p.getServer(), p.getUUID(), id)) return say(c, "Only its manager or an official can link storage.");
                            var hit = p.pick(6, 0, false);
                            if (!(hit instanceof net.minecraft.world.phys.BlockHitResult bh) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return say(c, "Look at a chest, barrel or vault inside the plot.");
                            return say(c, dev.neoplex.core.building.Buildings.link(p.getServer(), p.getGameProfile().getName(), p.getUUID(), id, p.serverLevel(), bh.getBlockPos()));
                        }))
                        .then(literal("mark").then(argument("job", StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.neoplex.core.building.StorageMarker.JOBS, b))
                                .executes(c -> {
                                    String err = dev.neoplex.core.building.StorageMarker.start(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "job"));
                                    return err == null ? 1 : say(c, err);
                                })))
                        .then(literal("stopmark").executes(c -> { dev.neoplex.core.building.StorageMarker.cancel(c.getSource().getPlayerOrException()); return 1; }))
                        .then(literal("areas").executes(c -> {
                            var p = c.getSource().getPlayerOrException();
                            String id = StringArgumentType.getString(c, "id");
                            if (!dev.neoplex.core.building.Buildings.canRun(p.getServer(), p.getUUID(), id)) return say(c, "Only its manager or an official can view storage areas.");
                            dev.neoplex.core.building.StorageMarker.show(p, id);
                            p.displayClientMessage(net.minecraft.network.chat.Component.literal("Showing the storage areas for 30 seconds"), true);
                            return 1;
                        }))
                        .then(literal("unmark").then(argument("area", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                .executes(c -> say(c, dev.neoplex.core.building.StorageMarker.removeArea(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "area") - 1)))))
                        .then(literal("book").executes(c -> {
                            var p = c.getSource().getPlayerOrException();
                            String id = StringArgumentType.getString(c, "id");
                            var b = dev.neoplex.core.building.Buildings.get(p.getServer(), id);
                            if (b == null) return say(c, "No such building.");
                            String kind = dev.neoplex.core.building.Buildings.kind(b);
                            if (!kind.equals("market") && !kind.equals("farm") && !kind.equals("bank")) return say(c, "Only markets and banks have a book.");
                            if (!dev.neoplex.core.building.Buildings.canRun(p.getServer(), p.getUUID(), id)) return say(c, "Only its manager or an official can make its book.");
                            String err = dev.neoplex.core.market.CounterBook.certify(p, id, kind);
                            if (err != null) return say(c, err);
                            dev.neoplex.core.building.Buildings.log(p.getServer(), id, p.getGameProfile().getName() + " made the counter book");
                            return say(c, "Here's " + dev.neoplex.core.building.Buildings.name(b) + "'s book. Put it on a lectern inside the plot.");
                        }))
                        .then(literal("manager").then(argument("player", StringArgumentType.word())
                                .executes(c -> say(c, dev.neoplex.core.building.Buildings.setManager(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "player"))))))
                        .then(literal("extend").executes(c -> say(c, dev.neoplex.core.building.Buildings.extend(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id")))))
                        .then(literal("remove").executes(c -> say(c, dev.neoplex.core.building.Buildings.remove(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id"))))));
    }

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg(msg), false);
        return 1;
    }

    private static GameProfile one(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return dev.neoplex.core.gov.PlayerArg.one(c);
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
        b.append("\n Employee wage ").append(Economies.fmt(Government.wageNow(server))).append(" per active hour, paid by whoever hired them.");
        return say(c, b.toString());
    }

    static String rolesInfo(MinecraftServer server) {
        StringBuilder b = new StringBuilder("Government roles:");
        for (Role r : Role.values()) {
            b.append("\n ").append(r.pretty).append(" (").append(r.name().toLowerCase()).append(r.custom ? ", custom" : "").append("): ")
                    .append(Government.seats(r)).append(" seat(s), pay ").append(Economies.fmt(Government.roleWage(server, r))).append(" an hour. Powers: ")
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

    /** Gives bank money to the treasury. It can't be undone. */
    private static int donate(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        long n = LongArgumentType.getLong(c, "amount");
        MinecraftServer server = c.getSource().getServer();
        String below = dev.neoplex.core.bank.BankService.refuse(server, p.getUUID(), "donate");
        if (below != null) return say(c, below);
        if (Economies.get().bank(p.getUUID()) < n) return say(c, "You don't have " + Economies.fmt(n) + " in your bank.");
        long got = Economies.get().withdrawBank(p.getUUID(), n);
        Treasury.receive(server, Treasury.DONATION, got);
        dev.neoplex.core.economy.Statement.add(server, p.getUUID(), dev.neoplex.core.economy.Statement.Kind.DONATION, got);
        Government.announce(server, p.getGameProfile().getName() + " donated " + Economies.fmt(got) + " to the government.");
        Warehouse.log(server, "[gov] " + p.getGameProfile().getName() + " donated " + got);
        return say(c, "Donated " + Economies.fmt(got) + " to the government. Thank you. Donations can't be taken back.");
    }

    private static int fine(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return fineWith(c, one(c), LongArgumentType.getLong(c, "amount"), StringArgumentType.getString(c, "reason"));
    }

    private static int fineWith(CommandContext<CommandSourceStack> c, GameProfile g, long n, String why) {
        MinecraftServer server = c.getSource().getServer();
        ServerPlayer target = server.getPlayerList().getPlayer(g.getId());
        var ch = Payments.chargeWithDebt(server, g.getId(), target, n, Treasury.PENALTY, dev.neoplex.core.economy.Statement.Kind.FINE, 0, why);
        if (ch.toDebt() > 0) dev.neoplex.core.rules.StatusService.startDebtCountdown(server, g.getId(), "a court fine");
        Warehouse.log(server, "[court] " + c.getSource().getTextName() + " fined " + g.getName() + " " + n + ": " + why);
        if (target != null) target.sendSystemMessage(dev.neoplex.core.Theme.msg("You were fined " + Economies.fmt(n) + ": " + why + "."));
        return say(c, "Fined " + g.getName() + " " + Economies.fmt(n) + (ch.toDebt() > 0 ? ". Their bank is at " + Economies.fmt(dev.neoplex.core.bank.BankService.balance(server, g.getId())) + " now." : "."));
    }




    private static int list(CommandContext<CommandSourceStack> c, boolean openOnly) {
        var lines = Policy.list(c.getSource().getServer(), openOnly);
        return say(c, lines.isEmpty() ? (openOnly ? "No unused economy warrants. /handle list shows all of them." : "No economy warrants yet.")
                : (openOnly ? "Unused economy warrants:\n " : "Economy warrants:\n ") + String.join("\n ", lines));
    }

    private static int settings(CommandContext<CommandSourceStack> c) {
        StringBuilder b = new StringBuilder("Settings an economy warrant can change:");
        Policy.settings().forEach((k, v) -> b.append(' ').append(k).append('=').append(v.get()).append(','));
        b.append(" plus stopBuying <item>, resumeBuying <item>, targetPrice <item> <price|auto>, targetSupply <item> <amount|auto>.");
        return say(c, b.toString());
    }

    private GovCommands() {}
}

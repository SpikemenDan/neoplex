package dev.neoplex.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.market.PriceHistory;
import dev.neoplex.core.market.Shipping;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;

import java.util.function.Predicate;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /ship for everyone, /gov dock for the President and Infrastructure Minister, /ppadmin port for admins. */
public final class ShipCommands {

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSystemMessage(Theme.msg(msg));
        return 1;
    }

    private static int say(CommandContext<CommandSourceStack> c, Component msg) {
        return say(c, msg.getString());
    }

    private static Predicate<CommandSourceStack> licensers() {
        return s -> s.hasPermission(2) || (s.getPlayer() != null && Government.has(s.getServer(), s.getPlayer().getUUID(), Role.PRESIDENT, Role.MINISTER));
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(literal("ship")
                .executes(c -> say(c, Shipping.status(c.getSource().getPlayerOrException())))
                .then(literal("ports").executes(c -> say(c, Shipping.listPorts(c.getSource().getServer()))))
                .then(literal("docks").executes(c -> say(c, Shipping.listDocks(c.getSource().getServer())))));

        // The government decides who gets a dock (user 2026-12-23: licences are the government's choice).
        d.register(literal("gov").then(literal("dock").requires(licensers())
                .then(literal("add").then(argument("player", GameProfileArgument.gameProfile()).then(argument("pos", BlockPosArgument.blockPos()).executes(c -> {
                    var g = dev.neoplex.core.gov.PlayerArg.one(c);
                    return say(c, Shipping.addDock(c.getSource().getServer(), g.getId(), g.getName(), c.getSource().getLevel(),
                            BlockPosArgument.getLoadedBlockPos(c, "pos"), c.getSource().getTextName()));
                }))))
                .then(literal("remove").then(argument("pos", BlockPosArgument.blockPos()).executes(c ->
                        say(c, Shipping.removeDock(c.getSource().getServer(), c.getSource().getLevel(), BlockPosArgument.getLoadedBlockPos(c, "pos"), c.getSource().getTextName())))))
                .then(literal("close").then(argument("dock", StringArgumentType.greedyString()).executes(c ->
                        say(c, Shipping.removeDock(c.getSource().getServer(), StringArgumentType.getString(c, "dock"), c.getSource().getTextName())))))
                .then(literal("list").executes(c -> say(c, Shipping.listDocks(c.getSource().getServer()))))));

        d.register(literal("ppadmin").requires(s -> s.hasPermission(2))
                .then(literal("port")
                        .then(literal("add").then(argument("name", StringArgumentType.word())
                                .executes(c -> say(c, Shipping.addPort(c.getSource().getServer(), StringArgumentType.getString(c, "name"), c.getSource().getPlayerOrException(), Config.PORT_RADIUS.get())))
                                .then(argument("radius", IntegerArgumentType.integer(1, 512))
                                        .executes(c -> say(c, Shipping.addPort(c.getSource().getServer(), StringArgumentType.getString(c, "name"), c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "radius")))))))
                        .then(literal("retire").then(argument("name", StringArgumentType.word()).executes(c -> say(c, Shipping.retirePort(c.getSource().getServer(), StringArgumentType.getString(c, "name"))))))
                        .then(literal("remove").then(argument("name", StringArgumentType.word()).executes(c -> say(c, Shipping.removePort(c.getSource().getServer(), StringArgumentType.getString(c, "name"))))))
                        .then(literal("list").executes(c -> say(c, Shipping.listPorts(c.getSource().getServer())))))
                .then(literal("shipday").executes(c -> say(c, Shipping.newDay(c.getSource().getServer(), PriceHistory.dayNow()))))
                .then(literal("shipdocks").executes(c -> { Shipping.processDocks(c.getSource().getServer()); return say(c, "Docks processed."); })));
    }

    private ShipCommands() {}
}

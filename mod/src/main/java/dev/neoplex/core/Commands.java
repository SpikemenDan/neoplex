package dev.neoplex.core;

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
import dev.neoplex.core.rules.MarketService;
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
 * Player commands: /pp, /pp status, /pp debt pay, /land price, /bounty, /market.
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
                        .then(literal("plunderer").executes(c -> requestStatus(c, Status.PLUNDERER))))
                .then(literal("debt").then(literal("pay")
                        .then(argument("amount", LongArgumentType.longArg(1)).executes(Commands::payDebt)))));

        d.register(literal("bank").executes(c -> {
            BankMenu.open(c.getSource().getPlayerOrException());
            return 1;
        }));

        d.register(literal("land").then(literal("price").executes(Commands::landPrice)));

        d.register(literal("bounty").executes(c -> {
            c.getSource().sendSystemMessage(BountyService.describe(c.getSource().getServer()));
            return 1;
        }));

        d.register(literal("market")
                .then(literal("prices").executes(Commands::marketPrices))
                .then(literal("sell").executes(c -> sell(c, false))
                        .then(literal("all").executes(c -> sell(c, true)))));

        d.register(literal("ppadmin").requires(s -> s.hasPermission(2))
                .then(literal("setstatus").then(argument("player", EntityArgument.player())
                        .then(literal("protected").executes(c -> forceStatus(c, Status.PROTECTED)))
                        .then(literal("plunderer").executes(c -> forceStatus(c, Status.PLUNDERER)))))
                .then(literal("warrant").then(argument("player", EntityArgument.player())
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
                            c.getSource().sendSuccess(() -> Component.literal("Bounty cleared."), true);
                            return 1;
                        })))
                .then(literal("selftest").then(literal("credit").executes(c -> {
                    if (!net.neoforged.fml.ModList.get().isLoaded("numismatics")) {
                        c.getSource().sendFailure(Component.literal("Numismatics isn't installed."));
                        return 0;
                    }
                    var lines = dev.neoplex.core.bank.CreditSelfTest.run(c.getSource().getServer());
                    lines.forEach(l -> c.getSource().sendSuccess(() -> Component.literal(l), false));
                    return lines.stream().allMatch(l -> l.startsWith("PASS")) ? 1 : 0;
                })))
                .then(literal("info").then(argument("player", EntityArgument.player())
                        .executes(c -> info(c.getSource(), EntityArgument.getPlayer(c, "player"))))));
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
        sb.append("\nZone: ").append(ZoneService.inSafeZone(p) ? "safe" : "plunder");
        src.sendSystemMessage(Component.literal(sb.toString()));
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
            c.getSource().sendSystemMessage(Component.literal("You have no debt."));
            return 0;
        }
        if (!Payments.tryCharge(server, p, amount)) {
            c.getSource().sendSystemMessage(Component.literal("You don't have " + Economies.fmt(amount) + "."));
            return 0;
        }
        r.debt -= amount;
        d.setDirty();
        c.getSource().sendSystemMessage(Component.literal("Paid " + Economies.fmt(amount) + ". Debt left: " + Economies.fmt(r.debt) + "."));
        return 1;
    }

    /** Prices are only ever shown for the chunk you're standing in. */
    private static int landPrice(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var server = c.getSource().getServer();
        ServerLevel level = p.serverLevel();
        ChunkPos cp = p.chunkPosition();
        if (Opac.owner(level, p.blockPosition()) != null) {
            c.getSource().sendSystemMessage(Component.literal("This chunk is already owned."));
            return 0;
        }
        if (LandRules.check(server, p.getUUID(), level, cp.x, cp.z) != LandRules.Verdict.OK) {
            c.getSource().sendSystemMessage(Component.literal(Config.REFUSAL_MESSAGE.get()));
            return 0;
        }
        long price = LandRules.price(server, p.getUUID(), level, cp.x, cp.z);
        c.getSource().sendSystemMessage(Component.literal("This chunk costs " + Economies.fmt(price) + " for you."));
        return 1;
    }

    private static int marketPrices(CommandContext<CommandSourceStack> c) {
        StringBuilder sb = new StringBuilder("Government market buys:");
        MarketService.prices().forEach((id, price) -> sb.append("\n  ").append(id).append(": ").append(Economies.fmt(price)));
        c.getSource().sendSystemMessage(Component.literal(sb.toString()));
        return 1;
    }

    private static int sell(CommandContext<CommandSourceStack> c, boolean all) throws CommandSyntaxException {
        c.getSource().sendSystemMessage(MarketService.sell(c.getSource().getPlayerOrException(), all));
        return 1;
    }

    private static int forceStatus(CommandContext<CommandSourceStack> c, Status s) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        StatusService.forceSet(c.getSource().getServer(), p.getUUID(), s);
        c.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().getName() + " is now " + s.pretty() + "."), true);
        return 1;
    }

    private static int grantWarrant(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        String dim = DimensionArgument.getDimension(c, "dimension").dimension().location().toString();
        int chunks = IntegerArgumentType.getInteger(c, "chunks");
        PPData d = PPData.get(c.getSource().getServer());
        d.warrants.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).put(dim, chunks);
        d.setDirty();
        c.getSource().sendSuccess(() -> Component.literal("Warrant: " + p.getGameProfile().getName() + " may claim " + chunks + " chunks in " + dim + "."), true);
        return 1;
    }

    private static int setDebt(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        long amount = LongArgumentType.getLong(c, "amount");
        PPData d = PPData.get(c.getSource().getServer());
        d.player(p.getUUID()).debt = amount;
        d.setDirty();
        c.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().getName() + "'s debt set to " + Economies.fmt(amount) + "."), true);
        return 1;
    }

    /** Government payment (mints money): pays debt first if configured, the rest into the bank. */
    private static int adminPay(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        long amount = LongArgumentType.getLong(c, "amount");
        Payments.pay(c.getSource().getServer(), p.getUUID(), amount);
        c.getSource().sendSuccess(() -> Component.literal("Paid " + p.getGameProfile().getName() + " " + Economies.fmt(amount) + "."), true);
        return 1;
    }

    private static int startBounty(CommandContext<CommandSourceStack> c, ServerPlayer target) {
        ServerPlayer t = BountyService.start(c.getSource().getServer(), target);
        c.getSource().sendSuccess(() -> Component.literal(t == null ? "Nobody online to put a bounty on." : "Bounty started on " + t.getGameProfile().getName() + "."), true);
        return t == null ? 0 : 1;
    }

    private Commands() {}
}

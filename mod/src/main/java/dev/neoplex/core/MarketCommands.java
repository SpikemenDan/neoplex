package dev.neoplex.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.BaseValues;
import dev.neoplex.core.market.PriceBook;
import dev.neoplex.core.market.Warehouse;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * /price, and the admin tools for the government market: warehouse vaults, certified counters, the treasury and
 * the list of items the government won't buy. There is deliberately no buy or sell command: trading happens at
 * counters.
 */
public final class MarketCommands {

    public static void register(CommandDispatcher<CommandSourceStack> d, CommandBuildContext ctx) {
        d.register(literal("price").executes(MarketCommands::price));

        d.register(literal("ppadmin").requires(s -> s.hasPermission(2))
                .then(warehouseNode())
                .then(counterNode())
                .then(bankNode())
                .then(literal("treasury").executes(MarketCommands::treasury)
                        .then(literal("print").then(argument("amount", LongArgumentType.longArg(1)).executes(c -> {
                            long n = LongArgumentType.getLong(c, "amount");
                            Treasury.print(c.getSource().getServer(), n, "admin " + c.getSource().getTextName());
                            Warehouse.log(c.getSource().getServer(), "[treasury] " + c.getSource().getTextName() + " printed " + n);
                            c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Printed " + Economies.fmt(n) + " into the treasury (logged)."), true);
                            return 1;
                        }))))
                .then(literal("market")
                        .then(literal("stop").then(argument("item", ItemArgument.item(ctx)).executes(c -> notBought(c, true))))
                        .then(literal("allow").then(argument("item", ItemArgument.item(ctx)).executes(c -> notBought(c, false))))));
    }

    /** Warehouse vault tools: admins, and the Infrastructure Minister or President through /gov. */
    public static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> warehouseNode() {
        return literal("warehouse")
                        .then(literal("add").then(argument("pos", BlockPosArgument.blockPos()).executes(c -> vault(c, true))))
                        .then(literal("remove").then(argument("pos", BlockPosArgument.blockPos()).executes(c -> vault(c, false))))
                        .then(literal("list").executes(MarketCommands::warehouseList))
                        .then(literal("audit").executes(MarketCommands::audit))
                        .then(literal("accept").executes(c -> {
                            Warehouse.acceptStock(c.getSource().getServer());
                            c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Current warehouse stock accepted as correct for the audit."), true);
                            return 1;
                        }));
    }

    /** Certified bank books: admins, and the Treasurer, Minister or President through /gov. */
    public static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> bankNode() {
        return literal("bank").then(literal("book").then(argument("name", StringArgumentType.word()).executes(c -> {
            String name = StringArgumentType.getString(c, "name");
            String err = dev.neoplex.core.market.CounterBook.certify(c.getSource().getPlayerOrException(), name, "bank");
            if (err != null) { c.getSource().sendFailure(dev.neoplex.core.Theme.msg(err)); return 0; }
            c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Certified bank book " + name + ". Put it on a lectern: players right-click it to bank. Set its coin vault with bank vault " + name + " <pos>."), true);
            return 1;
        })))
                .then(literal("vault").then(argument("name", StringArgumentType.word()).then(argument("pos", BlockPosArgument.blockPos())
                        .executes(c -> counterSet(c, "intake", true)))))
                .then(literal("government").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    var hit = p.pick(6, 0, false);
                    if (!(hit instanceof net.minecraft.world.phys.BlockHitResult bh) || !dev.neoplex.core.bank.AtmService.isAtm(p.level().getBlockState(bh.getBlockPos()))) {
                        c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Look at an ATM (bank terminal)."));
                        return 0;
                    }
                    var hitPos = bh.getBlockPos();
                    if (!c.getSource().hasPermission(2) && !dev.neoplex.core.bank.AtmService.onGovernmentLand(p.serverLevel(), hitPos)) {
                        c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Only ATMs on government land can be made government ATMs."));
                        return 0;
                    }
                    var server = c.getSource().getServer();
                    var key = Warehouse.key(p.level(), hitPos);
                    var a = dev.neoplex.core.bank.AtmService.savedAtm(server, key);
                    if (a == null) { a = new PPData.Atm(null, 0); PPData.get(server).atms.put(key, a); }
                    a.owner = null;
                    a.fee = 0;
                    PPData.get(server).setDirty();
                    Warehouse.log(server, "[bank] " + p.getGameProfile().getName() + " made ATM " + key + " a government ATM");
                    c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("That ATM now belongs to the government: free to use, backed by the treasury."), true);
                    return 1;
                }));
    }

    public static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> counterNode() {
        return literal("counter")
                        .then(literal("book").then(argument("name", StringArgumentType.word()).executes(c -> {
                            String err = dev.neoplex.core.market.CounterBook.certify(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "name"), "market");
                            if (err != null) { c.getSource().sendFailure(dev.neoplex.core.Theme.msg(err)); return 0; }
                            c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Certified market book for counter " + StringArgumentType.getString(c, "name")
                                    + ". Put it on a lectern, then set its Stock chest with counter stock. Any older book for this counter no longer works."), true);
                            return 1;
                        })))
                        .then(literal("farmbook").then(argument("name", StringArgumentType.word()).executes(c -> {
                            String err = dev.neoplex.core.market.CounterBook.certify(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "name"), "farm");
                            if (err != null) { c.getSource().sendFailure(dev.neoplex.core.Theme.msg(err)); return 0; }
                            c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Certified farmer's market book for counter " + StringArgumentType.getString(c, "name")
                                    + ". Put it on a lectern, then set its Stock chest with counter stock. Any older book for this counter no longer works."), true);
                            return 1;
                        })))
                        .then(literal("stock").then(argument("name", StringArgumentType.word()).then(argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> counterSet(c, "stock", false)))))
                        .then(literal("intake").then(argument("name", StringArgumentType.word()).then(argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> counterSet(c, "intake", false)))))
                        .then(literal("shelf").then(argument("name", StringArgumentType.word()).then(argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> counterSet(c, "shelf", false)))))
                        .then(literal("remove").then(argument("name", StringArgumentType.word()).executes(MarketCommands::counterRemove)))
                        .then(literal("list").executes(MarketCommands::counterList));
    }

    private static int price(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var held = p.getMainHandItem();
        if (held.isEmpty()) { c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Hold an item to see its price.")); return 0; }
        String id = PriceBook.id(held);
        Warehouse.refresh(c.getSource().getServer());
        int n = dev.neoplex.core.market.MarketList.bundle(id); // how many trade at once
        boolean food = held.has(DataComponents.FOOD);
        if (Warehouse.importGood(id)) {
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(id + ": the farmer's market imports this from " + dev.neoplex.core.Config.MAINLAND_NAME.get()
                    + " for " + Economies.fmt(Warehouse.importPrice(id, n)) + (n == 1 ? " each" : " per " + n) + ". It doesn't buy it back."));
            return 1;
        }
        if (!Warehouse.traded(id)) {
            c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(id + ": the government only trades raw materials, crops and food, so players set this price. Base value "
                    + PriceBook.fmtUnit(BaseValues.of(id)) + "."));
            return 1;
        }
        String msg = id + ": " + PriceBook.fmtUnit(Warehouse.price(id)) + " each. Sell " + n + ": " + Economies.fmt(Warehouse.sellQuote(id, n))
                + ", buy " + n + ": " + Economies.fmt(Warehouse.buyQuote(id, n, food)) + (food ? " (with the food surcharge)" : "")
                + ". Warehouse stock " + Warehouse.stock(id) + " of a normal " + Math.round(Warehouse.target(id))
                + ". Target price " + PriceBook.fmtUnit(Warehouse.targetPrice(id)) + "."
                + (Warehouse.tradable(held) ? "" : " The government doesn't trade this item.")
                + (Warehouse.bought(id) ? "" : " The government isn't buying it right now.");
        c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(msg));
        return 1;
    }

    private static int vault(CommandContext<CommandSourceStack> c, boolean add) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        var level = c.getSource().getLevel();
        String key = Warehouse.key(level, pos);
        MinecraftServer server = c.getSource().getServer();
        PPData d = PPData.get(server);
        if (add) {
            if (!c.getSource().hasPermission(2) && !dev.neoplex.core.bank.AtmService.onGovernmentLand(level, pos)) {
                c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Warehouse storage must be on government land."));
                return 0;
            }
            if (level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null) {
                c.getSource().sendFailure(dev.neoplex.core.Theme.msg("That block has no item storage. Use a Create Item Vault."));
                return 0;
            }
            if (!d.vaults.contains(key)) d.vaults.add(key);
            Warehouse.forceLoad(server, key, true);
        } else {
            d.vaults.remove(key);
            Warehouse.forceLoad(server, key, false);
        }
        d.setDirty();
        Warehouse.refresh(server);
        String block = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg((add ? "Registered " : "Removed ") + block + " at " + pos.toShortString()
                + (add ? " as government warehouse storage." : " from the warehouse.")), true);
        return 1;
    }

    private static int warehouseList(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        Warehouse.refresh(server);
        PPData d = PPData.get(server);
        StringBuilder sb = new StringBuilder("Warehouse: " + (Warehouse.isOpen() ? "open" : "closed") + ", " + Warehouse.slotsUsed() + "/"
                + Warehouse.slotsTotal() + " slots used, " + d.vaults.size() + " registered blocks.");
        for (String k : d.vaults) sb.append("\n  ").append(k).append(Warehouse.handler(server, k) == null ? " (not readable)" : "");
        List<Map.Entry<String, Long>> top = new ArrayList<>(Warehouse.allStock().entrySet());
        top.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        for (int i = 0; i < Math.min(10, top.size()); i++) sb.append("\n  ").append(top.get(i).getValue()).append("x ").append(top.get(i).getKey());
        c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(sb.toString()));
        return 1;
    }

    private static int audit(CommandContext<CommandSourceStack> c) {
        Map<String, Long> gaps = Warehouse.audit(c.getSource().getServer(), false);
        if (gaps.isEmpty()) { c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg("Audit: stock matches the market's records.")); return 1; }
        StringBuilder sb = new StringBuilder("Audit gaps (counted minus expected):");
        gaps.forEach((id, g) -> sb.append("\n  ").append(id).append(": ").append(g > 0 ? "+" : "").append(g));
        c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(sb.toString()));
        return 1;
    }

    private static int counterSet(CommandContext<CommandSourceStack> c, String what, boolean isBank) throws CommandSyntaxException {
        String name = StringArgumentType.getString(c, "name");
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        var level = c.getSource().getLevel();
        String key = Warehouse.key(level, pos);
        MinecraftServer server = c.getSource().getServer();
        PPData d = PPData.get(server);
        PPData.Counter counter = d.counters.get(name);
        {
            if (counter == null) { c.getSource().sendFailure(dev.neoplex.core.Theme.msg("No counter called " + name + ". Make its book first with counter book " + name + ".")); return 0; }
            boolean counterIsBank = "bank".equals(counter.kind);
            if (counterIsBank != isBank) {
                c.getSource().sendFailure(dev.neoplex.core.Theme.msg(counterIsBank
                        ? name + " is a bank counter. Use bank vault " + name + " <pos> instead."
                        : name + " is a market counter, not a bank counter."));
                return 0;
            }
            if (isBank && !what.equals("intake")) {
                c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Bank counters only have a single coin vault (bank vault)."));
                return 0;
            }
            if (!c.getSource().hasPermission(2) && !dev.neoplex.core.bank.AtmService.onGovernmentLand(level, pos)) {
                c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Government counter and bank storage must be on government land."));
                return 0;
            }
            if (level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null) {
                c.getSource().sendFailure(dev.neoplex.core.Theme.msg("That block has no item storage (use a chest, barrel or vault)."));
                return 0;
            }
            if (what.equals("stock")) counter.intake = Warehouse.with(counter.intake, key); // one more chest to sell into and buy from
            else if (what.equals("intake")) {
                if (isBank && counter.intake != null && !counter.intake.isEmpty() && !counter.intake.equals(key))
                    Warehouse.forceLoad(server, counter.intake, false);
                counter.intake = key;
            } else counter.shelf = key;
            Warehouse.forceLoad(server, key, true);
        }
        d.setDirty();
        Warehouse.refresh(server);
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Counter " + name + (what.equals("stock") ? ": Stock chest added at " : ": " + what + " set to ") + pos.toShortString() + "."), true);
        return 1;
    }

    private static int counterRemove(CommandContext<CommandSourceStack> c) {
        String name = StringArgumentType.getString(c, "name");
        MinecraftServer server = c.getSource().getServer();
        PPData d = PPData.get(server);
        PPData.Counter existing = d.counters.get(name);
        if (existing == null) { c.getSource().sendFailure(dev.neoplex.core.Theme.msg("No counter called " + name + ".")); return 0; }
        if (dev.neoplex.core.building.Buildings.get(server, name) != null) {
            c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Counter " + name + " belongs to a government building. Remove the building instead."));
            return 0;
        }
        if ("bank".equals(existing.kind) && !c.getSource().hasPermission(2)) {
            var sp = c.getSource().getPlayer();
            if (sp == null || !dev.neoplex.core.gov.Government.can(server, sp.getUUID(), dev.neoplex.core.building.Buildings.perm("bank"))) {
                c.getSource().sendFailure(dev.neoplex.core.Theme.msg("Removing a bank counter requires the bank power."));
                return 0;
            }
        }
        d.counters.remove(name);
        for (String k : Warehouse.stockKeys(existing)) Warehouse.forceLoad(server, k, false);
        if (existing.shelf != null && !existing.shelf.isEmpty()) Warehouse.forceLoad(server, existing.shelf, false);
        d.setDirty();
        Warehouse.refresh(server);
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("Counter " + name + " removed."), true);
        return 1;
    }

    private static int counterList(CommandContext<CommandSourceStack> c) {
        PPData d = PPData.get(c.getSource().getServer());
        StringBuilder sb = new StringBuilder("Market counters: " + d.counters.size());
        d.counters.forEach((n, k) -> sb.append("\n  ").append(n).append(k.pos == null || k.pos.isEmpty() ? " (book not on a lectern yet)" : " on the lectern at " + k.pos)
                .append(k.kind.equals("bank") ? ", vault " + (k.intake == null ? "none" : k.intake) : ", Stock " + (Warehouse.stockKeys(k).isEmpty() ? "none" : String.join(", ", Warehouse.stockKeys(k)))));
        c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(sb.toString()));
        return 1;
    }

    static int treasury(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        long[] m = Treasury.positions(server);
        PPData d = PPData.get(server);
        String msg = "Treasury " + Economies.fmt(m[0]) + ". Banks " + Economies.fmt(m[1]) + ". Coins in circulation " + Economies.fmt(m[2])
                + ". Held for bounties " + Economies.fmt(m[4]) + ". Owed by banks below zero " + Economies.fmt(m[3]) + ". Money issued " + Economies.fmt(d.issued) + "."
                + (m[2] < 0 ? " WARNING: more money exists than was ever issued." : "")
                + "\nLast 7 days: bought from players " + Economies.fmt(Treasury.flowTotal(server, Treasury.GOV_PURCHASE, 7))
                + ", sold to players " + Economies.fmt(Treasury.flowTotal(server, Treasury.GOV_SALE, 7))
                + ", penalties " + Economies.fmt(Treasury.flowTotal(server, Treasury.PENALTY, 7))
                + ", fees " + Economies.fmt(Treasury.flowTotal(server, Treasury.FEES, 7))
                + ", land " + Economies.fmt(Treasury.flowTotal(server, Treasury.LAND, 7))
                + ", bounties " + Economies.fmt(Treasury.flowTotal(server, Treasury.BOUNTY, 7))
                + ", quests " + Economies.fmt(Treasury.flowTotal(server, Treasury.QUESTS, 7))
                + ", ship bounties " + Economies.fmt(Treasury.flowTotal(server, Treasury.SHIP_BOUNTY, 7))
                + ", credit lent " + Economies.fmt(Treasury.flowTotal(server, Treasury.CREDIT_LENT, 7))
                + ", debt repaid " + Economies.fmt(Treasury.flowTotal(server, Treasury.DEBT_REPAID, 7))
                + ", player trades " + Economies.fmt(Treasury.flowTotal(server, Treasury.TRADE, 7)) + ".";
        c.getSource().sendSystemMessage(dev.neoplex.core.Theme.msg(msg));
        return 1;
    }

    private static int notBought(CommandContext<CommandSourceStack> c, boolean stop) {
        String id = BuiltInRegistries.ITEM.getKey(ItemArgument.getItem(c, "item").getItem()).toString();
        dev.neoplex.core.gov.Policy.setBuying(c.getSource().getServer(), id, stop, c.getSource().getTextName());
        c.getSource().sendSuccess(() -> dev.neoplex.core.Theme.msg("The government " + (stop ? "stops buying " : "buys again: ") + id + "."), true);
        return 1;
    }

    private MarketCommands() {}
}

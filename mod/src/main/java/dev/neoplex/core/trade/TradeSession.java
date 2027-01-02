package dev.neoplex.core.trade;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Statement;
import dev.neoplex.core.market.PriceBook;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * One trade between two players. Each side has a 16-slot offer and a money offer (from their bank).
 * Both must accept; any change to either offer clears both accepts. Items sit in the session while
 * offered and go back to their owner if the trade is cancelled.
 */
public final class TradeSession {
    final ServerPlayer[] players = new ServerPlayer[2];
    final SimpleContainer[] offers = {new SimpleContainer(16), new SimpleContainer(16)};
    final long[] money = new long[2];
    final boolean[] accepted = new boolean[2];
    final TradeMenu[] menus = new TradeMenu[2];
    private boolean done;

    TradeSession(ServerPlayer a, ServerPlayer b) {
        players[0] = a;
        players[1] = b;
    }

    boolean offers(int side) {
        return money[side] > 0 || !offers[side].isEmpty();
    }

    /** Only one side is giving anything: it's a gift. */
    boolean isGift() {
        return offers(0) != offers(1);
    }

    int side(ServerPlayer p) {
        return players[0] == p ? 0 : 1;
    }

    void open() {
        for (int i = 0; i < 2; i++) {
            final int side = i;
            ServerPlayer p = players[i];
            ServerPlayer other = players[1 - i];
            p.openMenu(new SimpleMenuProvider((id, inv, pl) -> menus[side] = new TradeMenu(id, inv, this, side),
                    Component.literal("Trade: you | " + other.getGameProfile().getName())));
        }
        refreshAll();
    }

    /** Something in an offer changed: nobody's acceptance stands any more. */
    void changed() {
        if (accepted[0] || accepted[1]) {
            accepted[0] = accepted[1] = false;
            String msg = "Offer changed — check and accept again.";
            for (int i = 0; i < 2; i++) {
                players[i].displayClientMessage(Component.literal(msg), true);
                if (menus[i] != null) menus[i].say(msg);
            }
        }
        refreshAll();
    }

    void refreshAll() {
        for (TradeMenu m : menus) if (m != null) m.refresh();
    }

    void addMoney(int side, long delta) {
        long want = Math.max(0, money[side] + delta);
        long bank = dev.neoplex.core.economy.Purse.enabled() ? Economies.get().carried(players[side]) : Economies.get().bank(players[side].getUUID()); // trades are paid in cash
        if (want > bank) {
            String msg = "You only have " + Economies.fmt(bank) + (dev.neoplex.core.economy.Purse.enabled() ? " in cash." : " in the bank.");
            players[side].displayClientMessage(Component.literal(msg), true);
            if (menus[side] != null) menus[side].say(msg);
            want = bank;
        }
        if (want != money[side]) {
            money[side] = want;
            changed();
        } else if (menus[side] != null) {
            menus[side].refresh();
        }
    }

    void toggleAccept(int side) {
        if (done) return;
        accepted[side] = !accepted[side];
        refreshAll();
        if (accepted[0] && accepted[1]) complete();
    }

    private void complete() {
        var eco = Economies.get();
        for (int i = 0; i < 2; i++) {
            if ((dev.neoplex.core.economy.Purse.enabled() ? eco.carried(players[i]) : eco.bank(players[i].getUUID())) < money[i]) {
                accepted[0] = accepted[1] = false;
                for (ServerPlayer p : players) p.sendSystemMessage(dev.neoplex.core.Theme.msg(players[i].getGameProfile().getName() + " no longer has the money they offered."));
                refreshAll();
                return;
            }
        }
        done = true;
        long totalCash = 0;
        if (!dev.neoplex.core.economy.Purse.enabled()) {
            long[] moved = new long[2];
            for (int i = 0; i < 2; i++) moved[i] = eco.withdrawBank(players[i].getUUID(), money[i]);
            for (int i = 0; i < 2; i++) {
                long put = Statement.credit(players[i].getServer(), players[1 - i].getUUID(), Statement.Kind.TRADE_IN, moved[i], 0, players[i].getGameProfile().getName());
                if (put < moved[i]) {
                    long back = eco.depositBank(players[i].getUUID(), moved[i] - put);
                    if (back < moved[i] - put) {
                        dev.neoplex.core.economy.Purse.addValue(players[i], moved[i] - put - back);
                        dev.neoplex.core.economy.Purse.sync(players[i]);
                    }
                }
                totalCash += put;
                Statement.add(players[i].getServer(), players[i].getUUID(), Statement.Kind.TRADE_OUT, put, 0, players[1 - i].getGameProfile().getName());
            }
        } else {
            long[] taken = new long[2];
            for (int i = 0; i < 2; i++) taken[i] = eco.takeCarried(players[i], money[i]);
            for (int i = 0; i < 2; i++) {
                dev.neoplex.core.economy.Purse.addValue(players[1 - i], taken[i]);
                dev.neoplex.core.economy.Purse.sync(players[1 - i]);
                totalCash += taken[i];
                Statement.add(players[i].getServer(), players[i].getUUID(), Statement.Kind.TRADE_OUT, taken[i], 0, players[1 - i].getGameProfile().getName());
                Statement.add(players[i].getServer(), players[1 - i].getUUID(), Statement.Kind.TRADE_IN, taken[i], 0, players[i].getGameProfile().getName());
            }
        }
        boolean gift = isGift();
        String tag = gift ? "[gift]" : "[trade]";
        List<ItemStack> from0 = drain(offers[0]), from1 = drain(offers[1]);
        // Learn and log before handing items over: Inventory.add empties the stacks it merges.
        dev.neoplex.core.market.PriceHistory.addVolume(players[0].getServer(), totalCash);
        NeoplexCore.LOGGER.info(tag + " {} gave {} + {} | {} gave {} + {}",
                players[0].getGameProfile().getName(), describe(from0), money[0],
                players[1].getGameProfile().getName(), describe(from1), money[1]);
        // Every trade is court evidence.
        dev.neoplex.core.market.Warehouse.log(players[0].getServer(), tag + " " + players[0].getGameProfile().getName() + " gave "
                + describe(from0) + " + " + money[0] + " | " + players[1].getGameProfile().getName() + " gave " + describe(from1) + " + " + money[1]);
        dev.neoplex.core.economy.Treasury.flow(players[0].getServer(), dev.neoplex.core.economy.Treasury.TRADE, totalCash);
        giveAll(players[1], from0);
        giveAll(players[0], from1);
        for (ServerPlayer p : players) dev.neoplex.core.Notify.bar(p, gift ? "Gift sent." : "Trade complete.");
        finish();
    }

    private static List<ItemStack> drain(SimpleContainer c) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.removeItemNoUpdate(i);
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static void giveAll(ServerPlayer p, List<ItemStack> items) {
        for (ItemStack s : items) if (!p.getInventory().add(s)) p.drop(s, false);
        p.inventoryMenu.broadcastChanges();
    }

    private static String describe(List<ItemStack> items) {
        if (items.isEmpty()) return "nothing";
        List<String> parts = new ArrayList<>();
        for (ItemStack s : items) parts.add(s.getCount() + "x " + PriceBook.id(s));
        return String.join(", ", parts);
    }

    /** Cancel and give every offered item back to its owner. */
    void cancel(String reason) {
        if (done) return;
        done = true;
        for (int i = 0; i < 2; i++) giveAll(players[i], drain(offers[i]));
        for (ServerPlayer p : players) dev.neoplex.core.Notify.bar(p, "Trade cancelled" + (reason == null ? "." : ": " + reason));
        finish();
    }

    private void finish() {
        TradeManager.ended(this);
        for (int i = 0; i < 2; i++) {
            ServerPlayer p = players[i];
            if (p.containerMenu == menus[i]) p.closeContainer();
        }
    }

    boolean isDone() {
        return done;
    }
}

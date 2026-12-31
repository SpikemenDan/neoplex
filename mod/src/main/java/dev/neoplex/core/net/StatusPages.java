package dev.neoplex.core.net;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.trade.TradeManager;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** Two pages of the Status tab: "debt" to pay some of it, and "trade" to pick who to trade with. */
final class StatusPages {
    private static final String DEBT = "debt", TRADE = "trade";

    static boolean owns(String page) { return page.equals(DEBT) || PlayerPicker.owns(page, TRADE); }

    static List<Row> rows(ServerPlayer p, String page) { return page.equals(DEBT) ? debt(p) : trade(p, page); }

    static Row debtLink(long debt) { return Row.link("minecraft:paper", "Debt", Economies.fmt(debt), RED, MenuPayload.PAGE + DEBT); }

    static Row tradeLink(ServerPlayer p) {
        ServerPlayer asks = asking(p);
        return Row.link("minecraft:emerald", "Trade", asks == null ? "" : asks.getGameProfile().getName() + " Is Asking", CORAL, MenuPayload.PAGE + TRADE);
    }

    private static List<Row> debt(ServerPlayer p) {
        PlayerRecord r = PPData.get(p.server).player(p.getUUID());
        var eco = Economies.get();
        long bank = eco.bank(p.getUUID()), carried = eco.carried(p);
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Status", ""));
        rows.add(Row.section("Debt"));
        rows.add(Row.row("minecraft:paper", "Debt", Economies.fmt(r.debt), r.debt > 0 ? RED : WHITE));
        rows.add(Row.row(COIN, "Bank", Economies.fmt(bank), WHITE));
        rows.add(Row.row("minecraft:bundle", "Carried", Economies.fmt(carried), WHITE));
        if (r.debt > 0) rows.add(Row.amount("Amount", Math.max(1, Math.min(r.debt, bank + carried)), "Pay",
                Row.confirm("Pay {} Plex?", r.cashFirst ? "The money you carry goes first, then your bank." : "Your bank goes first, then the money you carry.", "Pay {} Plex", "pp debt pay {}")));
        return rows;
    }

    private static List<Row> trade(ServerPlayer p, String page) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Status", ""));
        rows.add(Row.section("Trade"));
        ServerPlayer asks = asking(p);
        if (asks != null) {
            String name = asks.getGameProfile().getName();
            rows.add(Row.section("Wants to Trade"));
            rows.add(Row.row("minecraft:player_head", name, "", WHITE));
            rows.add(Row.button("Decline " + name, "trade deny " + name));
            rows.add(Row.button("Accept " + name, "trade accept " + name));
        }
        List<Row> others = PlayerPicker.rows(p, page, false, k -> {
            if (asks != null && k.id().equals(asks.getUUID())) return null;
            ServerPlayer other = p.server.getPlayerList().getPlayer(k.id());
            if (p.getUUID().equals(TradeManager.askedBy(k.id()))) return new PlayerPicker.Choice("Asked", CORAL, "");
            String why = TradeManager.unable(p, other);
            return why != null ? new PlayerPicker.Choice(why, GREY, "") : new PlayerPicker.Choice("Ask", WHITE, "trade " + k.name());
        });
        if (asks != null && others.size() == 1 && others.get(0).kind() == MenuPayload.NOTE) return rows; // only the one asking is online
        if (asks != null) rows.add(Row.section("Players"));
        rows.addAll(others);
        return rows;
    }

    private static ServerPlayer asking(ServerPlayer p) {
        UUID who = TradeManager.askedBy(p.getUUID());
        return who == null ? null : p.server.getPlayerList().getPlayer(who);
    }

    private StatusPages() {}
}

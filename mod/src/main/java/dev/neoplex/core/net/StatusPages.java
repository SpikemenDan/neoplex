package dev.neoplex.core.net;

import dev.neoplex.core.bank.BankService;
import dev.neoplex.core.data.MoneyLog;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Statement;
import dev.neoplex.core.trade.TradeManager;
import net.minecraft.server.level.ServerPlayer;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** Two pages of the Status tab: "money" is the player's own money log (the newest of it is on the tab itself), and "trade" picks who to trade with. */
final class StatusPages {
    private static final String MONEY = "money", TRADE = "trade";

    static boolean owns(String page) { return page.equals(MONEY) || page.startsWith(MONEY + ":") || PlayerPicker.owns(page, TRADE); }

    static List<Row> rows(ServerPlayer p, String page) { return PlayerPicker.owns(page, TRADE) ? trade(p, page) : money(p, page); }

    static Row tradeLink(ServerPlayer p) {
        ServerPlayer asks = asking(p);
        return Row.link("minecraft:emerald", "Trade", asks == null ? "" : asks.getGameProfile().getName() + " Is Asking", CORAL, MenuPayload.PAGE + TRADE);
    }

    /** The bank, in red while it's below zero. */
    static Row bank(ServerPlayer p) {
        long n = BankService.balance(p.server, p.getUUID());
        return Row.row(COIN, "Bank", Economies.fmt(n), n < 0 ? RED : WHITE);
    }

    /** The newest lines for the Status tab: the game shows as many as it has room for. */
    static List<Row> latest(ServerPlayer p) {
        MoneyLog log = PPData.get(p.server).player(p.getUUID()).log;
        List<Row> rows = new ArrayList<>();
        rows.add(Row.half(MenuPayload.LOG));
        if (log.entries.isEmpty()) { rows.add(Row.note("Nothing yet.")); return rows; }
        rows.add(Row.link("minecraft:writable_book", "Full Log", "", GREY, MenuPayload.PAGE + MONEY));
        rows.add(Row.row("minecraft:gold_nugget", "Paid to Debt", Economies.fmt(log.debtPaid), CORAL));
        for (int i = log.entries.size() - 1; i >= Math.max(0, log.entries.size() - LATEST); i--) rows.add(line(log.entries.get(i)));
        return rows;
    }

    private static Row line(MoneyLog.Entry e) {
        Statement.Kind k = Statement.Kind.of(e.kind());
        String note = (e.count() > 0 ? String.format(Locale.ROOT, "%,d ", e.count()) : "") + e.note();
        String label = k == null ? e.note() : note.isEmpty() ? k.label.replaceFirst(":? ?(for |on |With )?\\{}$", "") : k.label.replace("{}", note);
        Statement.Side side = k == null ? Statement.Side.MOVED : k.side;
        String value = (e.amount() > 0 ? "+" : "") + Economies.fmt(e.amount()) + (e.debt() > 0 ? String.format(Locale.ROOT, " (%,d to Debt)", e.debt()) : "");
        return Row.row("", label.trim(), value, e.debt() > 0 ? CORAL : side == Statement.Side.EARNED ? GREEN : side == Statement.Side.LOST ? RED : side == Statement.Side.SPENT ? WHITE : GREY);
    }

    private static final int LATEST = 12, WEEK = 7, PER_PAGE = 50;

    private static List<Row> money(ServerPlayer p, String page) {
        MoneyLog log = PPData.get(p.server).player(p.getUUID()).log;
        int at = 0;
        try { if (page.startsWith(MONEY + ":")) at = Math.max(0, Integer.parseInt(page.substring(MONEY.length() + 1))); } catch (NumberFormatException ignored) {}
        List<Row> rows = new ArrayList<>();
        rows.add(at == 0 ? Row.back("Status", "") : Row.back("Newer", at <= PER_PAGE ? MONEY : MONEY + ":" + (at - PER_PAGE)));
        rows.add(Row.section(MenuPayload.LOG));
        long today = LocalDate.now().toEpochDay();
        if (at == 0) {
            Map<String, Long> week = log.totals(today, WEEK);
            Map<Statement.Side, Long> sides = new EnumMap<>(Statement.Side.class);
            Map<String, Long> spent = new LinkedHashMap<>();
            week.forEach((id, n) -> {
                Statement.Kind k = Statement.Kind.of(id);
                if (k == null) return;
                sides.merge(k.side, n, Long::sum);
                if (k.side == Statement.Side.SPENT || k.side == Statement.Side.LOST) spent.merge(k.plain, -n, Long::sum);
            });
            rows.add(Row.half("Last 7 Days"));
            rows.add(Row.row("", "Earned", Economies.fmt(sides.getOrDefault(Statement.Side.EARNED, 0L)), GREEN));
            rows.add(Row.row("", "Spent", Economies.fmt(-sides.getOrDefault(Statement.Side.SPENT, 0L)), WHITE));
            rows.add(Row.row("", "Lost", Economies.fmt(-sides.getOrDefault(Statement.Side.LOST, 0L)), RED));
            rows.add(Row.half("Paid to Debt"));
            rows.add(Row.row("", "Last 7 Days", Economies.fmt(week.getOrDefault("debt", 0L)), CORAL));
            rows.add(Row.row("", "In Total", Economies.fmt(log.debtPaid), CORAL));
            rows.add(bank(p));
            if (!spent.isEmpty()) rows.add(Row.section("Where It Went, Last 7 Days"));
            spent.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).forEach(e -> rows.add(Row.row("", e.getKey(), Economies.fmt(e.getValue()), WHITE)));
        }
        long day = Long.MIN_VALUE;
        int from = log.entries.size() - 1 - at;
        if (from < 0) { rows.add(Row.note("Nothing yet.")); return rows; }
        for (int i = from; i >= 0 && i > from - PER_PAGE; i--) {
            MoneyLog.Entry e = log.entries.get(i);
            LocalDate d = Instant.ofEpochMilli(e.at()).atZone(ZoneId.systemDefault()).toLocalDate();
            if (d.toEpochDay() != day) {
                day = d.toEpochDay();
                rows.add(Row.section(day == today ? "Today" : day == today - 1 ? "Yesterday" : d.format(DateTimeFormatter.ofPattern("MMMM d", Locale.ROOT))));
            }
            rows.add(line(e));
        }
        if (from >= PER_PAGE) rows.add(Row.link("minecraft:writable_book", "Older", "", GREY, MenuPayload.PAGE + MONEY + ":" + (at + PER_PAGE)));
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

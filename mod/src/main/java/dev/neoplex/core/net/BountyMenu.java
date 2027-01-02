package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.rules.BountyService;
import dev.neoplex.core.rules.PlacedBounties;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** The Bounties tab: today's, the placed ones and your own, "place" to pick someone and "place:ID" for how much. */
final class BountyMenu {
    private static final String PLACE = "place";

    static List<Row> rows(ServerPlayer p, String page) {
        if (PlayerPicker.owns(page, PLACE)) return pick(p, page);
        var who = page.startsWith(PLACE + ":") ? PlayerPicker.get(p.server, page.substring(PLACE.length() + 1)) : null;
        return who == null ? all(p) : amount(p, who);
    }

    private static List<Row> all(ServerPlayer p) {
        List<Row> b = new ArrayList<>();
        List<String> placed = PlacedBounties.describe(p.server);
        b.add(Row.heading("Bounties", "", WHITE));
        b.add(Row.action("Place a Bounty", MenuPayload.PAGE + PLACE));
        b.add(Row.section("Today's Bounty"));
        b.add(Row.note(BountyService.describe(p.server).getString()));
        b.add(Row.section("Placed by Players"));
        if (placed.isEmpty()) b.add(Row.note("None right now."));
        for (String line : placed) {
            int i = line.indexOf(" on "), j = line.lastIndexOf(": ");
            if (i > 0 && j > i) b.add(Row.row("minecraft:skeleton_skull", line.substring(i + 4, j), line.substring(j + 2), CORAL));
            else b.add(Row.note(line));
        }
        var mine = PlacedBounties.by(p.server, p.getUUID());
        if (!mine.isEmpty()) b.add(Row.section("Placed by You"));
        mine.forEach((name, n) -> {
            b.add(Row.row("minecraft:player_head", name, Economies.fmt(n), WHITE));
            b.add(Row.button("Cancel " + name, Row.confirm("Cancel the Bounty on " + name + "?", Economies.fmt(n) + " goes back to your bank.", "Cancel Bounty", "bounty cancel " + name)));
        });
        return b;
    }

    private static List<Row> pick(ServerPlayer p, String page) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Bounties", ""));
        rows.add(Row.section("Place a Bounty"));
        rows.addAll(PlayerPicker.whitelistRows(p, page, k -> new PlayerPicker.Choice(k.online() ? "Online" : "Offline", k.online() ? GREEN : GREY, MenuPayload.PAGE + PLACE + ":" + k.id())));
        return rows;
    }

    private static List<Row> amount(ServerPlayer p, PlayerPicker.Known who) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Players", PLACE));
        rows.add(Row.section("Bounty on " + who.name()));
        long bank = dev.neoplex.core.bank.BankService.balance(p.server, p.getUUID());
        rows.add(Row.row(COIN, "Bank", Economies.fmt(bank), bank < 0 ? RED : WHITE));
        if (bank < 0) rows.add(Row.note(dev.neoplex.core.bank.BankService.refuse(p.server, p.getUUID(), "place bounties")));
        else rows.add(Row.amount("Amount", Config.PLACED_BOUNTY_MIN.get(), "Place", Row.confirm("Put {} Plex on " + who.name() + "?",
                "You pay it from your bank now, and everyone is told. If nobody claims it in " + Config.PLACED_BOUNTY_HOURS.get() + " hours, it comes back.", "Pay {} Plex", "bounty place " + who.id() + " {}")));
        return rows;
    }

    private BountyMenu() {}
}

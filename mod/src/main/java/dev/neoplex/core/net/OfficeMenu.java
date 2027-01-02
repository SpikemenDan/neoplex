package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Law;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.gov.Role.Perm;
import dev.neoplex.core.land.GovLand;
import dev.neoplex.core.land.LandNames;
import dev.neoplex.core.land.LandRules;
import dev.neoplex.core.land.Plots;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.PlacedBounties;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/**
 * What an official can do, on the Government tab: a box named after their role with a page for each of its powers. Someone
 * without the power gets neither the link nor the page, and the commands behind the buttons check it once more.
 */
final class OfficeMenu {
    static final String LAND = "govland";
    private static final String STAFF = "staff", HIRE = "staff:hire", TREASURY = "treasury", FINE = "fine", WARRANTS = "warrants", WARRANT = "warrant", PERMITS = "permits", BOUNTIES = "bounties", BOUNTY = "bounty", WAREHOUSE = "warehouse";

    static boolean owns(String page) {
        String base = page.split("[:?]", 2)[0];
        return List.of(STAFF, TREASURY, FINE, WARRANTS, WARRANT, PERMITS, BOUNTIES, BOUNTY, LAND, WAREHOUSE, ShipMenu.DOCKS).contains(base) || RulesMenu.owns(page);
    }

    private static boolean can(ServerPlayer p, Perm perm) { return Government.can(p.server, p.getUUID(), perm); }

    static void links(List<Row> g, ServerPlayer p) {
        List<Row> mine = new ArrayList<>();
        Role role = Government.roleOf(p.server, p.getUUID());
        PPData d = PPData.get(p.server);
        if (can(p, Perm.HIRE)) {
            long owed = 0, myCount = 0, total = d.employees.size();
            for (var e : d.employees.entrySet()) {
                if (e.getValue().equals(role.name())) { myCount++; owed += owed(p, e.getKey()); }
            }
            String count = myCount == total ? String.valueOf(myCount) : myCount + " Yours · " + total + " Total";
            mine.add(Row.link("minecraft:player_head", "Employees", owed > 0 ? Economies.fmt(owed) + " to Pay" : count, owed > 0 ? CORAL : GREY, MenuPayload.PAGE + STAFF));
        }
        if (can(p, Perm.TREASURY)) mine.add(Row.link("minecraft:gold_ingot", "Treasury", Economies.fmt(Treasury.balance(p.server)), WHITE, MenuPayload.PAGE + TREASURY));
        if (can(p, Perm.LAND_WARRANTS)) {
            mine.add(Row.link("minecraft:filled_map", "Buy or Give Up Land", "", GREY, MenuPayload.PAGE + LAND));
            mine.add(Row.link("minecraft:oak_sign", "Land Warrants", "", GREY, MenuPayload.PAGE + PERMITS));
        }
        if (ShipMenu.givesDocks(p)) mine.add(Row.link("minecraft:barrel", "Docks", "", GREY, MenuPayload.PAGE + ShipMenu.DOCKS));
        if (can(p, Perm.WAREHOUSE)) mine.add(Row.link("minecraft:chest", "Warehouse", ShipMenu.full(), GREY, MenuPayload.PAGE + WAREHOUSE));
        if (can(p, Perm.COURT)) mine.add(Row.link("minecraft:gold_nugget", "Fine Someone", "", GREY, MenuPayload.PAGE + FINE));
        if (can(p, Perm.COURT) || can(p, Perm.ENFORCE)) {
            int n = Law.active(p.server).size();
            mine.add(Row.link("minecraft:writable_book", "Court Warrants", n == 0 ? "None" : n + " Active", n == 0 ? GREY : CORAL, MenuPayload.PAGE + WARRANTS));
        }
        if (can(p, Perm.ENFORCE)) mine.add(Row.link("minecraft:skeleton_skull", "Government Bounties", "", GREY, MenuPayload.PAGE + BOUNTIES));
        RulesMenu.link(mine, p);
        if (mine.isEmpty()) return;
        g.add(Row.section(role == null ? "" : role.pretty));
        g.addAll(mine);
    }

    /** The page, or null when this player may not see it. */
    static List<Row> rows(ServerPlayer p, String page) {
        if (RulesMenu.owns(page)) return RulesMenu.rows(p, page);
        if (page.startsWith(STAFF)) return !can(p, Perm.HIRE) ? null : PlayerPicker.owns(page, HIRE) ? hire(p, page) : staff(p);
        if (page.equals(TREASURY)) return can(p, Perm.TREASURY) ? treasury(p) : null;
        if (page.startsWith(ShipMenu.DOCKS)) return ShipMenu.givesDocks(p) ? ShipMenu.docks(p, page) : null;
        if (page.equals(WAREHOUSE)) return can(p, Perm.WAREHOUSE) ? warehouse(p) : null;
        if (page.equals(LAND)) return land(p, "Government", "");
        if (page.startsWith(PERMITS)) return can(p, Perm.LAND_WARRANTS) ? permits(p, page) : null;
        if (page.startsWith(FINE)) return can(p, Perm.COURT) ? fine(p, page) : null;
        if (page.equals(WARRANTS)) return can(p, Perm.COURT) || can(p, Perm.ENFORCE) ? warrants(p) : null;
        if (page.startsWith(WARRANT)) return can(p, Perm.COURT) ? warrant(p, page) : null;
        return !can(p, Perm.ENFORCE) ? null : page.equals(BOUNTIES) ? bounties(p) : bounty(p, page);
    }

    private static List<Row> page(String back, String to, String title) { return new ArrayList<>(List.of(Row.back(back, to), Row.section(title))); }

    private static String hours(long n) { return n + (n == 1 ? " Hour" : " Hours"); }
    private static String chunks(long n) { return n + (n == 1 ? " Chunk" : " Chunks"); }

    // ---- Employees ----

    private static long owed(ServerPlayer p, UUID who) { return Government.wageNow(p.server) * PPData.get(p.server).player(who).owedHours; }

    private static List<Row> staff(ServerPlayer p) {
        PPData d = PPData.get(p.server);
        List<Row> rows = page("Government", "", "Employees");
        rows.add(Row.action("Hire Someone", MenuPayload.PAGE + HIRE));
        rows.add(Row.row(COIN, "Pay per Hour", Economies.fmt(Government.wageNow(p.server)), WHITE));
        Role role = Government.roleOf(p.server, p.getUUID());
        Map<String, List<UUID>> by = new LinkedHashMap<>(); // yours first, then the others' by who hired them
        by.put(role.name(), new ArrayList<>());
        d.employees.forEach((id, boss) -> by.computeIfAbsent(boss, k -> new ArrayList<>()).add(id));
        by.forEach((boss, ids) -> {
            if (ids.isEmpty()) return;
            boolean mine = boss.equals(role.name());
            Role of = Role.parse(boss);
            rows.add(Row.section(mine ? "Hired by You" : "Hired by " + (of == null ? "an Admin" : "the " + of.pretty)));
            for (UUID id : ids) {
                PlayerRecord r = d.player(id);
                long owed = owed(p, id);
                rows.add(Row.row("minecraft:player_head", r.lastName, r.owedHours == 0 ? "" : hours(r.owedHours) + " · " + Economies.fmt(owed), WHITE));
                // /gov fire allows any hiring role to dismiss any employee; Government.payroll restricts paying to the hiring role
                rows.add(Row.button("Fire " + r.lastName, Row.confirm("Fire " + r.lastName + "?", r.owedHours == 0 ? "They stop working for the government." : "They stop working for the government, and "
                        + hours(r.owedHours).toLowerCase() + " of work " + (r.owedHours == 1 ? "stays" : "stay") + " unpaid.", "Fire", "gov fire " + id)));
                if (mine && owed > 0) rows.add(Row.button("Pay " + r.lastName, Row.confirm("Pay " + r.lastName + " " + Economies.fmt(owed) + "?", "It comes from the treasury, for " + hours(r.owedHours).toLowerCase() + " of work.",
                        "Pay " + Economies.fmt(owed), "gov payroll " + id + " " + owed)));
            }
        });
        return rows;
    }

    private static List<Row> hire(ServerPlayer p, String page) {
        PPData d = PPData.get(p.server);
        List<Row> rows = page("Employees", STAFF, "Hire Someone");
        String wage = Economies.fmt(Government.wageNow(p.server));
        rows.addAll(PlayerPicker.rows(p, page, true, k -> {
            Role r = Government.roleOf(p.server, k.id());
            if (r != null) return new PlayerPicker.Choice(r.pretty, GREY, "");
            if (d.employees.containsKey(k.id())) return new PlayerPicker.Choice("Hired", GREEN, "");
            return new PlayerPicker.Choice("", WHITE, Row.confirm("Hire " + k.name() + "?", "They can work on government land, and earn " + wage + " for each active hour once you pay them.", "Hire", "gov hire " + k.id()));
        }));
        return rows;
    }

    // ---- Treasury ----

    private static List<Row> treasury(ServerPlayer p) {
        var s = p.server;
        long[] m = Treasury.positions(s);
        List<Row> rows = page("Government", "", "Treasury");
        rows.add(Row.half("Money"));
        money(rows, "minecraft:gold_ingot", "Treasury", m[0]);
        money(rows, COIN, "Banks", m[1]);
        money(rows, "minecraft:bundle", "Coins", m[2]);
        money(rows, "minecraft:skeleton_skull", "Held for Bounties", m[4]);
        money(rows, "minecraft:paper", "Debt Owed", m[3]);
        money(rows, "minecraft:gold_block", "Ever Made", PPData.get(s).issued);
        if (m[2] < 0) rows.add(Row.note("There's more money than was ever made. Tell an admin."));
        rows.add(Row.half("Last 7 Days"));
        String[][] flows = {{"Bought from Players", Treasury.GOV_PURCHASE}, {"Sold to Players", Treasury.GOV_SALE}, {"Wages", Treasury.WAGES}, {"Fines and Deaths", Treasury.PENALTY}, {"Fees", Treasury.FEES},
                {"Land", Treasury.LAND}, {"Shipping", Treasury.SHIPPING}, {"Donations", Treasury.DONATION}, {"Bounties", Treasury.BOUNTY}, {"Ship Bounties", Treasury.SHIP_BOUNTY}, {"Quests", Treasury.QUESTS},
                {"Credit Lent", Treasury.CREDIT_LENT}, {"Debt Repaid", Treasury.DEBT_REPAID}, {"Player Trades", Treasury.TRADE}};
        for (String[] f : flows) { long n = Treasury.flowTotal(s, f[1], 7); if (n > 0) money(rows, "", f[0], n); }
        if (rows.get(rows.size() - 1).kind() == MenuPayload.SECTION) rows.add(Row.note("Nothing yet."));
        return rows;
    }

    private static void money(List<Row> rows, String icon, String label, long n) { rows.add(Row.row(icon, label, Economies.fmt(n), n < 0 ? RED : WHITE)); }

    // ---- Government land: what's picked on the Land map, or the chunk they stand in ----

    static List<Row> land(ServerPlayer p, String back, String to) {
        if (!can(p, Perm.LAND_WARRANTS)) return null;
        List<Row> rows = page(back, to, "Buy or Give Up Land");
        List<long[]> cs = Plots.PICKED.getOrDefault(p.getUUID(), List.of());
        boolean here = cs.isEmpty();
        if (here) cs = List.of(new long[] {p.chunkPosition().x, p.chunkPosition().z});
        String which = here ? cs.get(0)[0] + "," + cs.get(0)[1] : "menu", n = chunks(cs.size());
        int gov = 0;
        for (long[] c : cs) {
            var claim = Opac.api(p.server).getServerClaimsManager().get(p.serverLevel().dimension().location(), (int) c[0], (int) c[1]);
            if (claim != null && dev.neoplex.core.land.Outskirts.GOVERNMENT.equals(claim.getPlayerId())) gov++;
        }
        rows.add(Row.section(here ? "The Chunk You're In" : "Picked on the Map: " + n));
        if (gov == cs.size()) {
            String why = GovLand.keeps(p, cs);
            long back2 = GovLand.refund(p, cs);
            rows.add(Row.row("minecraft:golden_helmet", "Owner", "The Government", WHITE));
            if (why != null) rows.add(Row.note(why));
            else {
                rows.add(Row.row(COIN, "Treasury Gets Back", Economies.fmt(back2), WHITE));
                rows.add(Row.button("Give Up " + n, Row.confirm("Give Up " + n + "?", (cs.size() == 1 ? "It becomes" : "They become") + " Rogue Lands again, and anyone can claim " + (cs.size() == 1 ? "it. " : "them. ")
                        + (back2 > 0 ? Economies.fmt(back2) + " goes back to the treasury." : "The treasury gets nothing back."), "Give It Up", "gov land sell " + which)));
            }
        } else {
            GovLand.Quote q = GovLand.quote(p, cs);
            long has = Treasury.balance(p.server);
            if (q.total() > 0) rows.add(Row.row(COIN, "Price", Economies.fmt(q.total()), WHITE));
            rows.add(Row.row("minecraft:gold_ingot", "Treasury", Economies.fmt(has), WHITE));
            if (q.error() != null) rows.add(Row.note(q.error()));
            else rows.add(Row.button("Buy " + n, Row.confirm("Buy " + n + " for the Government?", Economies.fmt(q.total()) + " comes out of the treasury (" + Economies.fmt(has) + " → " + Economies.fmt(has - q.total()) + "), and everyone is told.",
                    "Buy for " + Economies.fmt(q.total()), "gov land buy " + q.total() + " " + which)));
        }
        if (here) rows.add(Row.note("For other chunks, pick them on the Land map first."));
        return rows;
    }

    /** "permits" and "permits:ID": how many chunks someone may buy where that takes the government's word. */
    private static List<Row> permits(ServerPlayer p, String page) {
        var who = page.startsWith(PERMITS + ":") ? PlayerPicker.get(p.server, page.substring(PERMITS.length() + 1)) : null;
        Map<String, String> kinds = new LinkedHashMap<>(); // what the command calls it, and what people do
        if (Config.PLUNDERER_LAND_NEEDS_WARRANT.get()) kinds.put("land", "As a Drifter");
        for (String dim : Config.WARRANT_DIMENSIONS.get()) kinds.put(dim, "In " + switch (dim) { case "minecraft:the_nether" -> "the Nether"; case "minecraft:the_end" -> "the End"; default -> dim.substring(dim.indexOf(':') + 1).replace('_', ' '); });
        if (who == null || !who.online()) {
            List<Row> rows = page("Government", "", "Land Warrants");
            rows.addAll(PlayerPicker.rows(p, page.startsWith(PERMITS + ":") ? PERMITS : page, false, k -> {
                int n = kinds.keySet().stream().mapToInt(x -> left(p, k.id(), x)).sum();
                return new PlayerPicker.Choice(n == 0 ? "" : chunks(n), GREEN, MenuPayload.PAGE + PERMITS + ":" + k.id());
            }));
            return rows;
        }
        List<Row> rows = page("Players", PERMITS, "Land Warrants for " + who.name());
        rows.add(Row.section("Chunks They May Still Buy"));
        kinds.forEach((key, label) -> rows.add(Row.amount(label, left(p, who.id(), key), "Set", "gov warrant " + who.name() + " " + key + " {}")));
        return rows;
    }

    private static int left(ServerPlayer p, UUID who, String key) { return Math.max(0, LandRules.warrantChunksLeft(p.server, who, key.equals("land") ? LandRules.LAND_WARRANT : key)); }

    /** Whether what's in the markets' storage is what their records say. */
    private static List<Row> warehouse(ServerPlayer p) {
        var gaps = Warehouse.audit(p.server, false);
        List<Row> rows = page("Government", "", "Warehouse");
        rows.add(Row.row("minecraft:chest", "Storage", ShipMenu.full(), WHITE));
        rows.add(Row.section("Stock Check"));
        if (gaps.isEmpty()) { rows.add(Row.note("The stock matches the records.")); return rows; }
        gaps.entrySet().stream().sorted(Map.Entry.comparingByValue()).limit(100).forEach(e -> rows.add(Row.row(e.getKey(), ShipMenu.name(e.getKey()), String.format(java.util.Locale.ROOT, "%,d %s", Math.abs(e.getValue()), e.getValue() < 0 ? "Missing" : "Extra"), e.getValue() < 0 ? RED : WHITE)));
        if (gaps.size() > 100) rows.add(Row.note("And " + (gaps.size() - 100) + " more."));
        rows.add(Row.button("Accept This Count", Row.confirm("Accept This Count?", "What's in storage now becomes the record, so what's missing isn't looked for any more.", "Accept It", "gov warehouse accept")));
        return rows;
    }

    // ---- The court ----

    /** "fine", then "fine:ID" for how much, then "fine:ID:AMOUNT" for why. */
    private static List<Row> fine(ServerPlayer p, String page) {
        String[] at = page.split(":", 3);
        var who = at.length > 1 ? PlayerPicker.get(p.server, at[1]) : null;
        if (who == null) {
            List<Row> rows = page("Government", "", "Fine Someone");
            rows.addAll(PlayerPicker.rows(p, at.length > 1 ? FINE : page, true, k -> new PlayerPicker.Choice(k.online() ? "Online" : "", GREEN, MenuPayload.PAGE + FINE + ":" + k.id())));
            return rows;
        }
        long n = at.length > 2 ? number(at[2]) : 0;
        if (n <= 0) {
            List<Row> rows = page("Players", FINE, "Fine " + who.name());
            rows.add(Row.amount("Amount", 0, "Next", MenuPayload.PAGE + FINE + ":" + who.id() + ":{}"));
            return rows;
        }
        List<Row> rows = page("Amount", FINE + ":" + who.id(), "Fine " + who.name());
        rows.add(Row.row(COIN, "Fine", Economies.fmt(n), WHITE));
        rows.add(Row.input("Reason", "", "Fine", Row.confirm("Fine " + who.name() + " " + Economies.fmt(n) + "?", "For: {}. What they can't pay puts their bank below zero.", "Fine " + Economies.fmt(n), "gov fine " + who.id() + " " + n + " {}")));
        return rows;
    }

    static long number(String s) { return s.matches("\\d{1,12}") ? Long.parseLong(s) : 0; }

    private static final String[][] POWERS = {{"search", "Search Their Containers", "minecraft:spyglass"}, {"seize", "Take Their Items", "minecraft:chest"}, {"break", "Break Their Blocks", "minecraft:iron_pickaxe"}, {"move", "Move Their Ships", "minecraft:oak_boat"}};

    private static List<Row> warrants(ServerPlayer p) {
        List<Row> rows = page("Government", "", "Court Warrants");
        boolean court = can(p, Perm.COURT), moves = false;
        if (court) rows.add(Row.action("New Warrant", MenuPayload.PAGE + WARRANT));
        var active = Law.active(p.server);
        if (active.isEmpty()) rows.add(Row.note("None right now."));
        for (var w : active) {
            var who = PlayerPicker.get(p.server, w.target().toString());
            String name = who == null ? LandNames.ownerName(p.server, w.target()) : who.name();
            moves |= w.perms().contains("move");
            rows.add(Row.row("minecraft:player_head", name, String.join(", ", w.perms().stream().map(MenuPayload::tc).toList()) + " · " + w.left(), WHITE));
            if (court) rows.add(Row.button("End " + name, Row.confirm("End the Warrant on " + name + "?", "The Sheriff can't use it any more.", "End It", "warrant revoke " + w.target())));
        }
        if (moves && can(p, Perm.ENFORCE)) {
            rows.add(Row.section("Ships"));
            rows.add(Row.button("Take the Ship You're Looking At", Row.confirm("Take This Ship?", "Its owner loses their claim on it, and you can claim it. It has to be in a Safe Zone.", "Take It", "warrant unclaim")));
        }
        return rows;
    }

    /** "warrant" for who, "warrant:ID:search+seize" for what and how long, "warrant:ID:search+seize:HOURS" for why. */
    private static List<Row> warrant(ServerPlayer p, String page) {
        String[] at = page.split(":", 4);
        var who = at.length > 1 ? PlayerPicker.get(p.server, at[1]) : null;
        if (who == null) {
            List<Row> rows = page("Court Warrants", WARRANTS, "New Warrant");
            rows.addAll(PlayerPicker.rows(p, at.length > 1 ? WARRANT : page, true, k -> new PlayerPicker.Choice(k.online() ? "Online" : "", GREEN, MenuPayload.PAGE + WARRANT + ":" + k.id())));
            return rows;
        }
        List<String> on = new ArrayList<>(at.length > 2 ? List.of(at[2].split("\\+")) : List.of());
        on.removeIf(x -> !Law.PERMS.contains(x));
        String here = WARRANT + ":" + who.id() + ":";
        long hours = at.length > 3 ? Math.min(number(at[3]), Config.WARRANT_MAX_HOURS.get()) : 0;
        if (on.isEmpty() || hours <= 0) {
            List<Row> rows = page("Players", WARRANT, "Warrant on " + who.name());
            rows.add(Row.section("The Sheriff May"));
            for (String[] w : POWERS) {
                List<String> then = new ArrayList<>(on);
                if (!then.remove(w[0])) then.add(w[0]);
                rows.add(Row.link(w[2], w[1], on.contains(w[0]) ? "Yes" : "No", on.contains(w[0]) ? GREEN : GREY, MenuPayload.PAGE + here + String.join("+", then)));
            }
            if (!on.isEmpty()) {
                rows.add(Row.section("For How Long"));
                rows.add(Row.amount("Hours, up to " + Config.WARRANT_MAX_HOURS.get(), Config.WARRANT_DEFAULT_HOURS.get(), "Next", MenuPayload.PAGE + here + String.join("+", on) + ":{}"));
            }
            return rows;
        }
        String perms = String.join("+", on);
        List<Row> rows = page("Powers", here + perms, "Warrant on " + who.name());
        for (String[] w : POWERS) if (on.contains(w[0])) rows.add(Row.row(w[2], w[1], "", WHITE));
        rows.add(Row.row("minecraft:clock", "Lasts", hours(hours), WHITE));
        rows.add(Row.input("Reason", "", "Issue", Row.confirm("Issue the Warrant on " + who.name() + "?", "The Sheriff may use it for " + hours(hours).toLowerCase() + ". Reason: {}", "Issue It", "warrant issue " + who.id() + " " + perms + " " + hours + " {}")));
        return rows;
    }

    // ---- The Sheriff's bounties ----

    private static List<Row> bounties(ServerPlayer p) {
        List<Row> rows = page("Government", "", "Government Bounties");
        rows.add(Row.action("Place a Bounty", MenuPayload.PAGE + BOUNTY));
        rows.add(Row.row(COIN, "Left for Today", Economies.fmt(PlacedBounties.governmentLeft(p.server)), WHITE));
        var placed = PlacedBounties.byGovernment(p.server);
        if (!placed.isEmpty()) rows.add(Row.section("Placed"));
        placed.forEach((name, n) -> {
            rows.add(Row.row("minecraft:player_head", name, Economies.fmt(n), WHITE));
            rows.add(Row.button("Cancel " + name, Row.confirm("Cancel the Bounty on " + name + "?", Economies.fmt(n) + " goes back to the treasury.", "Cancel Bounty", "gov bounty cancel " + name)));
        });
        rows.add(Row.section("Daily Bounty"));
        long left = (PPData.get(p.server).extra.getLong("bountyPausedUntil") - System.currentTimeMillis() + 59_999) / 60_000;
        if (left > 0) {
            rows.add(Row.row("minecraft:clock", "Paused", (left >= 60 ? left / 60 + "h " : "") + left % 60 + "m left", CORAL));
            rows.add(Row.button("Start It Again", "gov bounty resume"));
        } else rows.add(Row.amount("Hours, up to " + Config.BOUNTY_PAUSE_MAX_HOURS.get(), Math.min(24, Config.BOUNTY_PAUSE_MAX_HOURS.get()), "Pause", Row.confirm("Pause the Daily Bounty?", "There's no new one for {} hours, and everyone is told.", "Pause", "gov bounty pause {}")));
        return rows;
    }

    private static List<Row> bounty(ServerPlayer p, String page) {
        var who = page.startsWith(BOUNTY + ":") ? PlayerPicker.get(p.server, page.substring(BOUNTY.length() + 1)) : null;
        if (who == null) {
            List<Row> rows = page("Government Bounties", BOUNTIES, "Place a Bounty");
            rows.addAll(PlayerPicker.whitelistRows(p, page.startsWith(BOUNTY + ":") ? BOUNTY : page, k -> new PlayerPicker.Choice(k.online() ? "Online" : "Offline", k.online() ? GREEN : GREY, MenuPayload.PAGE + BOUNTY + ":" + k.id())));
            return rows;
        }
        List<Row> rows = page("Players", BOUNTY, "Bounty on " + who.name());
        rows.add(Row.row(COIN, "Left for Today", Economies.fmt(PlacedBounties.governmentLeft(p.server)), WHITE));
        rows.add(Row.row("minecraft:gold_ingot", "Treasury", Economies.fmt(Treasury.balance(p.server)), WHITE));
        rows.add(Row.amount("Amount", Config.PLACED_BOUNTY_MIN.get(), "Place", Row.confirm("Put {} Plex on " + who.name() + "?", "The treasury pays it now, and everyone is told. If nobody claims it in " + Config.PLACED_BOUNTY_HOURS.get() + " hours, it comes back.",
                "Pay {} Plex", "gov bounty " + who.id() + " {}")));
        return rows;
    }

    private OfficeMenu() {}
}

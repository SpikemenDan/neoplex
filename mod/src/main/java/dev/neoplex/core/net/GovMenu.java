package dev.neoplex.core.net;

import dev.neoplex.core.building.Buildings;
import dev.neoplex.core.building.StorageMarker;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.market.MarketList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** The Government tab: who holds office, the government's buildings, and a page for each building. */
final class GovMenu {
    static List<Row> rows(ServerPlayer p, String page) {
        if (page.equals("new")) return newBuilding(p);
        if (page.startsWith("b:") && page.endsWith("/manager")) return manager(p, page.substring(2, page.length() - 8));
        if (page.startsWith("b:") && page.indexOf('/') > 0) return part(p, page.substring(2, page.indexOf('/')), page.substring(page.indexOf('/') + 1));
        if (page.startsWith("b:")) return building(p, page.substring(2));
        if (page.equals("officials")) return officials(p);
        if (page.startsWith("officials:")) { Role r = Role.parse(page.substring(10)); return r == null ? officials(p) : role(p, r); }
        if (OfficeMenu.owns(page)) { List<Row> office = OfficeMenu.rows(p, page); if (office != null) return office; }
        var server = p.getServer();
        PPData d = PPData.get(server);
        List<Row> g = new ArrayList<>();
        g.add(Row.heading("Government", "", CORAL));
        boolean setsUp = false;
        for (String k : Buildings.KINDS) setsUp |= Government.can(server, p.getUUID(), Buildings.perm(k));
        if (setsUp) g.add(Row.action("New Building", MenuPayload.PAGE + "new"));

        g.add(Row.section("Buildings"));
        List<String> ids = Buildings.ids(server);
        if (ids.isEmpty()) g.add(Row.note(setsUp ? "No buildings yet. Stand on government land to make one." : "No buildings yet."));
        for (String id : ids) {
            CompoundTag b = Buildings.get(server, id);
            var check = Buildings.checklist(server, id);
            long done = check.stream().filter(r -> (Boolean) r[1]).count();
            String value; int color;
            if (done < check.size()) { value = "Setting Up · " + done + " of " + check.size(); color = GREY; }
            else {
                int alerts = Buildings.alerts(server, id).size();
                value = alerts > 0 ? "Open · " + alerts + (alerts == 1 ? " Alert" : " Alerts") : "Open";
                color = alerts > 0 ? CORAL : GREEN;
            }
            g.add(Row.link(icon(Buildings.kind(b)), Buildings.name(b), value, color, MenuPayload.PAGE + "b:" + id));
        }

        int filled = 0;
        for (Role role : Role.values()) if (!Government.holders(server, role).isEmpty()) filled++;
        g.add(Row.section(""));
        g.add(Row.link("minecraft:golden_helmet", "Officials", filled + " of " + Role.values().size() + " Filled", GREY, MenuPayload.PAGE + "officials"));

        OfficeMenu.links(g, p);

        if (Government.can(server, p.getUUID(), Role.Perm.WAREHOUSE)) {
            List<Map.Entry<String, PPData.Counter>> unlinked = d.counters.entrySet().stream()
                    .filter(e -> Buildings.get(server, e.getKey()) == null).toList();
            if (!unlinked.isEmpty()) {
                g.add(Row.section("Unlinked Counters"));
                for (var e : unlinked) {
                    String cid = e.getKey();
                    g.add(Row.row("minecraft:lectern", cid, Buildings.pretty(e.getValue().kind), GREY));
                    g.add(Row.button("Remove " + cid, Row.confirm("Remove Counter " + cid + "?", "This counter isn't attached to a building. Removing it unlinks it from the market list.", "Remove", "gov counter remove " + cid)));
                }
            }
        }

        g.add(Row.section("Donate"));
        g.add(Row.input("Plex to Give", "", "Donate", Row.confirm("Donate {} Plex?", "It goes into the treasury and can't be taken back.", "Donate", "gov donate {}")));
        return g;
    }

    static String icon(String kind) {
        return switch (kind) { case "farm" -> "minecraft:hay_block"; case "bank" -> "minecraft:gold_block"; case "warehouse" -> "minecraft:barrel"; case "dock" -> "minecraft:oak_boat"; default -> "minecraft:lectern"; };
    }

    /** Who holds each office, and who works for the government. */
    static List<Row> officials(ServerPlayer p) {
        var server = p.getServer();
        PPData d = PPData.get(server);
        List<Row> g = new ArrayList<>();
        g.add(Row.back("Government", ""));
        g.add(Row.heading("Officials", "", CORAL));
        for (Role role : Role.values()) {
            var holders = Government.holders(server, role);
            g.add(Row.link(roleIcon(role), role.pretty, holders.isEmpty() ? "Vacant" : String.join(", ", holders.stream().map(u -> d.player(u).lastName).toList()), holders.isEmpty() ? GREY : WHITE, MenuPayload.PAGE + "officials:" + role.name()));
        }
        if (!d.employees.isEmpty()) {
            g.add(Row.section("Employees"));
            for (UUID u : d.employees.keySet()) g.add(Row.row("minecraft:player_head", d.player(u).lastName, "", WHITE));
        }
        return g;
    }

    /** What one office pays and may do. */
    private static List<Row> role(ServerPlayer p, Role role) {
        List<Row> g = new ArrayList<>();
        g.add(Row.back("Officials", "officials"));
        g.add(Row.heading(role.pretty, "", CORAL));
        var holders = Government.holders(p.server, role);
        int seats = Government.seats(role);
        g.add(Row.row("minecraft:player_head", seats == 1 ? "Held by" : "Held by, " + seats + " Seats", holders.isEmpty() ? "Nobody" : String.join(", ", holders.stream().map(u -> PPData.get(p.server).player(u).lastName).toList()), holders.isEmpty() ? GREY : WHITE));
        g.add(Row.row(COIN, "Pay", dev.neoplex.core.economy.Economies.fmt(Government.roleWage(p.server, role)) + " an Hour", WHITE));
        List<String> can = new ArrayList<>();
        for (Role.Perm x : Role.Perm.values()) if (x != Role.Perm.PROPOSE && (x == Role.Perm.HIRE ? Government.canHire(role) : role.can(x))) can.add(switch (x) {
            case HIRE -> "Hire and pay employees";
            case TREASURY -> "See the treasury";
            case WAREHOUSE -> "Run the markets, warehouse and docks";
            case BANK -> "Run the bank";
            case LAND_WARRANTS -> "Buy government land and give land warrants";
            case COURT -> "Fine players, and issue warrants and rule changes";
            case ENFORCE -> "Place bounties and use court warrants";
            case PROPOSE -> "";
        });
        if (role == Role.TREASURER) can.add("Make rule changes a justice approves");
        if (!can.isEmpty()) g.add(Row.section("Can"));
        for (String s : can) g.add(Row.row("minecraft:paper", s, "", WHITE));
        return g;
    }

    /** One building: what still needs doing, and a link to each of its pages. */
    static List<Row> building(ServerPlayer p, String id) {
        var server = p.getServer();
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Government", ""));
        CompoundTag b = Buildings.get(server, id);
        if (b == null) { rows.add(Row.note("This building doesn't exist any more.")); return rows; }
        String name = Buildings.name(b), kind = Buildings.kind(b), here = MenuPayload.PAGE + "b:" + id + "/";
        boolean runs = Buildings.canRun(server, p.getUUID(), id);
        boolean official = Government.can(server, p.getUUID(), Buildings.perm(kind));
        boolean sees = sees(p, id);
        var todo = Buildings.checklist(server, id).stream().filter(c -> !(Boolean) c[1]).toList();
        rows.add(Row.heading(name, (name.equals(Buildings.pretty(kind)) ? "" : Buildings.pretty(kind) + " · ") + (todo.isEmpty() ? "Open" : "Setting Up"), GREY));

        if (!todo.isEmpty()) {
            rows.add(Row.section("To Do"));
            for (Object[] c : todo) {
                String what = (String) c[0];
                boolean book = what.contains("Book"), marked = !book && !what.contains("Port");
                if (book && runs) rows.add(Row.action("Make the Counter Book", makeBook(id, name)));
                if (marked && runs) rows.add(Row.link("minecraft:gray_dye", what, (String) c[2], GREY, here + "storage"));
                else rows.add(Row.row("minecraft:gray_dye", what, (String) c[2], GREY));
            }
        }
        List<String> alerts = Buildings.alerts(server, id);
        if (!alerts.isEmpty() && sees) {
            rows.add(Row.section("Needs Attention"));
            for (String a : alerts) rows.add(Row.row("minecraft:bell", a, "", RED));
        }

        rows.add(Row.section(""));
        if (sees) {
            int n = Buildings.storage(server, id).size();
            rows.add(Row.link("minecraft:chest", "Storage", n + (n == 1 ? " Container" : " Containers"), GREY, here + "storage"));
            if (!Buildings.markets(kind).isEmpty()) {
                int low = Buildings.markets(kind).stream().mapToInt(m -> Buildings.lowStock(server, m).size()).sum();
                rows.add(Row.link("minecraft:wheat", "Low Stock", low == 0 ? "None" : low + (low == 1 ? " Item" : " Items"), low == 0 ? GREY : CORAL, here + "stock"));
            }
            rows.add(Row.link("minecraft:clock", "Activity", "", GREY, here + "activity"));
        }
        UUID m = Buildings.manager(b);
        String mName = m == null ? "None" : PPData.get(server).player(m).lastName;
        if (official) rows.add(Row.link("minecraft:player_head", "Manager", mName, m == null ? GREY : WHITE, here + "manager"));
        else rows.add(Row.row("minecraft:player_head", "Manager", mName, m == null ? GREY : WHITE));
        if (runs) rows.add(Row.link("minecraft:name_tag", "Settings", "", GREY, here + "settings"));
        return rows;
    }

    private static boolean sees(ServerPlayer p, String id) {
        return Buildings.canRun(p.getServer(), p.getUUID(), id) || Government.can(p.getServer(), p.getUUID(), Role.Perm.COURT);
    }

    private static String makeBook(String id, String name) {
        return Row.confirm("Make the Counter Book?", "Hold a Book and Quill in your main hand. It becomes " + name + "'s book, and any older book for it stops working.", "Make It", "gov building " + id + " book");
    }

    /** One of a building's own pages: storage, stock, activity or settings. */
    static List<Row> part(ServerPlayer p, String id, String what) {
        var server = p.getServer();
        List<Row> rows = new ArrayList<>();
        CompoundTag b = Buildings.get(server, id);
        rows.add(Row.back(b == null ? "Government" : Buildings.name(b), b == null ? "" : "b:" + id));
        if (b == null) { rows.add(Row.note("This building doesn't exist any more.")); return rows; }
        String name = Buildings.name(b), kind = Buildings.kind(b);
        boolean runs = Buildings.canRun(server, p.getUUID(), id);
        if (what.equals("settings") ? !runs : !sees(p, id)) { rows.add(Row.note("Only its staff can see this.")); return rows; }
        if (what.equals("stock") || what.startsWith("stock/")) return lowStock(p, id, name, kind, what.split("/", 3));
        switch (what) {
            case "storage" -> storage(rows, p, id, kind, runs);
            case "activity" -> {
                rows.add(Row.heading("Activity", "", GREY));
                var log = Buildings.logLines(b);
                if (log.isEmpty()) rows.add(Row.note("Nothing yet."));
                for (int i = 0; i < Math.min(20, log.size()); i++)
                    rows.add(Row.row("", log.get(i)[1], ago(Long.parseLong(log.get(i)[0])), GREY));
            }
            case "settings" -> {
                rows.add(Row.heading("Settings", "", GREY));
                rows.add(Row.input("Name", name, "gov building " + id + " name {}"));
                rows.add(Row.section("Plot"));
                int[] bx = Buildings.box(b);
                rows.add(Row.row("minecraft:grass_block", "Bounds", bx != null ? Buildings.boxSize(bx) + " Box" : Buildings.chunks(b).size() + (Buildings.chunks(b).size() == 1 ? " Chunk" : " Chunks"), WHITE));
                rows.add(Row.button("Show Plot", "gov building " + id + " showplot"));
                if (Government.can(server, p.getUUID(), Buildings.perm(kind)))
                    rows.add(Row.button("Resize Plot (2 Clicks)", "gov building " + id + " resize"));
                rows.add(Row.section(""));
                if (kind.equals("market") || kind.equals("farm") || kind.equals("bank")) rows.add(Row.button("Replace the Counter Book", makeBook(id, name)));
                if (kind.equals("bank") && Government.can(server, p.getUUID(), Role.Perm.BANK))
                    rows.add(Row.button("Make an ATM the Government's", Row.confirm("Make This ATM the Government's?", "The one you're looking at becomes free to use, backed by the treasury. Whoever owns it now doesn't any more.", "Make It", "gov bank government")));
                if (Government.can(server, p.getUUID(), Buildings.perm(kind)))
                    rows.add(Row.button("Remove Building", Row.confirm("Remove " + name + "?", "Its book stops working and its storage unlinks. Nothing inside is touched, and the land stays the government's.", "Remove It", "gov building " + id + " remove")));
            }
            default -> rows.add(Row.note("That page doesn't exist."));
        }
        return rows;
    }

    /**
     * What each market is short of, by type like the Prices tab, what's missing the most first; picking an item shows its stock and prices.
     * Pages: "stock" (the building's own market), "stock/&lt;market&gt;", "stock/&lt;market&gt;/&lt;item id&gt;".
     */
    private static List<Row> lowStock(ServerPlayer p, String id, String name, String kind, String[] at) {
        String here = "b:" + id + "/stock/", m = PricesMenu.FARM.equals(at.length > 1 ? at[1] : kind) ? PricesMenu.FARM : PricesMenu.GOV;
        List<Row> rows = new ArrayList<>();
        if (at.length > 2) {
            rows.add(Row.back("Low Stock", here + m));
            PricesMenu.about(rows, p, m, at[2]);
            return rows;
        }
        rows.add(Row.back(name, "b:" + id));
        rows.add(Row.heading("Low Stock", "", GREY));
        PricesMenu.choices(rows, m, here);
        Map<MarketList.Type, List<Buildings.Low>> types = new LinkedHashMap<>();
        for (var l : Buildings.lowStock(p.getServer(), m)) types.computeIfAbsent(l.item().type(), t -> new ArrayList<>()).add(l);
        if (types.isEmpty()) rows.add(Row.note("Nothing is running low."));
        var order = new ArrayList<>(types.keySet()); // the type that's missing the most in all is on top
        order.sort(Comparator.comparingLong(t -> types.get(t).stream().mapToLong(l -> l.stock() - l.normal()).sum()));
        for (var t : order) {
            var ls = types.get(t);
            StringBuilder b = new StringBuilder(MenuPayload.SLOTS);
            for (var l : ls) b.append(dev.neoplex.core.rules.MarketGroups.encodeSlotKey(l.item().id(), l.item().group(), l.item().members())).append('=').append(l.stock()).append('/').append(l.normal()).append(';');
            rows.add(Row.link(b.toString(), t.title, String.valueOf(ls.size()), CORAL, MenuPayload.PAGE + here + m + "/"));
        }
        return rows;
    }

    /** A box for each job storage can have, with the marked areas in it and a button to mark one more. */
    private static void storage(List<Row> rows, ServerPlayer p, String id, String kind, boolean runs) {
        var server = p.getServer();
        rows.add(Row.heading("Storage", "", GREY));
        boolean bankPower = Government.can(server, p.getUUID(), Buildings.perm("bank"));
        var areas = StorageMarker.areas(server, id);
        if (runs) rows.add(Row.action("Show Plot", "gov building " + id + " showplot"));
        if (runs && !areas.isEmpty()) rows.add(Row.button("Show Areas", "gov building " + id + " areas"));
        for (String job : StorageMarker.jobs(kind)) {
            String label = StorageMarker.label(job);
            boolean marks = runs && (!job.equals("vault") || bankPower);
            rows.add(Row.section(label));
            if (marks) rows.add(Row.button("Mark " + label, "gov building " + id + " mark " + job));
            int before = rows.size();
            for (int i = 0; i < areas.size(); i++) {
                String[] a = areas.get(i);
                if (!a[0].equals(job)) continue;
                rows.add(Row.row("", "Area " + (i + 1), a[2] + (a[2].equals("1") ? " Container" : " Containers") + " · " + a[1].split(" to ")[0], WHITE));
                if (marks) rows.add(Row.button("Remove Area " + (i + 1), Row.confirm("Remove This " + label + " Area?", "Its containers unlink. Nothing inside is touched.", "Remove", "gov building " + id + " unmark " + (i + 1))));
            }
            var counter = job.equals("stock") ? PPData.get(server).counters.get(id) : null;
            int held = counter == null ? 0 : dev.neoplex.core.market.Warehouse.held(server, counter).values().stream().mapToInt(Integer::intValue).sum();
            if (held > 0) rows.add(Row.row("minecraft:clock", "On Hold for up to an Hour", held + (held == 1 ? " Item" : " Items"), GREY));
            for (String at : StorageMarker.loose(server, id, job)) rows.add(Row.row("", "Container", at, WHITE));
            if (rows.size() == before) rows.add(Row.note(switch (job) {
                case "stock" -> "What players sell goes here, and what they can buy.";
                case "vault" -> "The bank's coins.";
                case "dock" -> "Goods waiting to be shipped.";
                default -> "Goods to hold back or ship.";
            }));
        }
    }

    static String ago(long at) {
        long m = Math.max(0, (System.currentTimeMillis() - at) / 60000);
        if (m < 1) return "now";
        if (m < 60) return m + " min";
        if (m < 60 * 24) return (m / 60) + " h";
        return (m / 1440) + (m / 1440 == 1 ? " day" : " days");
    }

    static List<Row> newBuilding(ServerPlayer p) {
        var server = p.getServer();
        List<Row> b = new ArrayList<>();
        b.add(Row.back("Government", ""));
        b.add(Row.heading("New Building", "", WHITE));
        int picked = dev.neoplex.core.land.Plots.PICKED.getOrDefault(p.getUUID(), List.of()).size();
        b.add(Row.note("Click two opposite corners on government land to mark the exact 3D plot, so multiple buildings can share a chunk or floor."));
        String[][] kinds = {
                {"market", "Buys and sells raw materials"},
                {"farm", "Crops, food and drinks"},
                {"bank", "Deposits, withdrawals and receipts"},
                {"warehouse", "Vaults that hold market stock"},
                {"dock", "Where shipments leave for the Mainland"}};
        b.add(Row.section("Mark Corners (2 Clicks)"));
        for (String[] k : kinds) {
            if (!Government.can(server, p.getUUID(), Buildings.perm(k[0]))) continue;
            b.add(Row.link(icon(k[0]), Buildings.pretty(k[0]), k[1], GREY, "gov building newbox " + k[0]));
        }
        b.add(Row.section(picked > 0 ? "Or Use Picked Chunks (" + picked + ")" : "Or Use This Chunk"));
        for (String[] k : kinds) {
            if (!Government.can(server, p.getUUID(), Buildings.perm(k[0]))) continue;
            String pretty = Buildings.pretty(k[0]);
            b.add(Row.link(icon(k[0]), pretty + " (Chunk Plot)", k[1], GREY, Row.confirm("Make This Plot a " + pretty + "?",
                    (picked > 0 ? "The " + picked + (picked == 1 ? " chunk" : " chunks") + " you picked become" : "The government chunk you're standing on becomes") + " a " + pretty + ". You can name it and link storage next.",
                    "Make It a " + pretty, "gov building new " + k[0])));
        }
        return b;
    }

    static List<Row> manager(ServerPlayer p, String id) {
        var server = p.getServer();
        PPData d = PPData.get(server);
        CompoundTag bl = Buildings.get(server, id);
        List<Row> b = new ArrayList<>();
        b.add(Row.back(bl == null ? "Government" : Buildings.name(bl), bl == null ? "" : "b:" + id));
        if (bl == null) return b;
        String name = Buildings.name(bl);
        b.add(Row.heading("Choose a Manager", "", WHITE));
        b.add(Row.note("Only hired employees can manage a building."));
        UUID cur = Buildings.manager(bl);
        if (d.employees.isEmpty()) b.add(Row.note("Nobody is hired yet."));
        for (UUID u : d.employees.keySet()) {
            String n = d.player(u).lastName;
            boolean now = u.equals(cur);
            b.add(Row.link("minecraft:player_head", n, now ? "Manager now" : "", now ? GREEN : GREY,
                    now ? "" : Row.confirm("Make " + n + " the Manager?", n + " can link storage and see stock, alerts and the log for " + name + ". They can't take money or goods.", "Make " + n + " Manager", "gov building " + id + " manager " + n)));
        }
        if (cur != null) b.add(Row.button("No Manager", Row.confirm("Remove the Manager?", name + " will have no manager.", "Remove", "gov building " + id + " manager none")));
        return b;
    }

    private GovMenu() {}
}

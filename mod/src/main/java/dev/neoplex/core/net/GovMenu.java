package dev.neoplex.core.net;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** The Government tab: who holds office, the government's buildings, and a page for each building. */
final class GovMenu {
    /** Demo buildings for the picture round only (-Dneoplexcore.menuPreview=true); the real ones come from building plots. */
    static final boolean PREVIEW = Boolean.getBoolean("neoplexcore.menuPreview");

    static List<Row> rows(ServerPlayer p, String page) {
        if (page.equals("new")) return newBuilding(p);
        if (page.startsWith("b:") && page.endsWith("/manager")) return manager(p, page.substring(2, page.length() - 8));
        if (page.startsWith("b:")) return building(p, page.substring(2));
        var server = p.getServer();
        PPData d = PPData.get(server);
        List<Row> g = new ArrayList<>();
        Role mine = Government.roleOf(server, p.getUUID());
        g.add(Row.heading("Government", mine != null ? "You: " + mine.pretty : "", CORAL));
        boolean runs = Government.can(server, p.getUUID(), Role.Perm.WAREHOUSE) || Government.can(server, p.getUUID(), Role.Perm.LAND_WARRANTS);
        if (runs) g.add(Row.action("New Building", MenuPayload.PAGE + "new"));

        g.add(Row.section("Buildings"));
        if (PREVIEW) {
            g.add(Row.link("minecraft:lectern", "Harbor Market", "Open · 1 Alert", CORAL, MenuPayload.PAGE + "b:harbor"));
            g.add(Row.link("minecraft:hay_block", "Riverside Farmer's Market", "Open", GREEN, MenuPayload.PAGE + "b:farm"));
            g.add(Row.link("minecraft:gold_block", "Plex Bank", "Open", GREEN, MenuPayload.PAGE + "b:bank"));
            g.add(Row.link("minecraft:barrel", "North Warehouse", "Setting Up · 2 of 4", GREY, MenuPayload.PAGE + "b:warehouse"));
            g.add(Row.link("minecraft:oak_boat", "East Dock", "Open", GREEN, MenuPayload.PAGE + "b:dock"));
        } else g.add(Row.note("No buildings yet."));

        g.add(Row.section("Officials"));
        for (Role role : Role.values()) {
            var ids = Government.holders(server, role);
            g.add(Row.row(roleIcon(role), role.pretty, ids.isEmpty() ? "Vacant" : String.join(", ", ids.stream().map(u -> d.player(u).lastName).toList()), ids.isEmpty() ? GREY : WHITE));
        }
        if (!d.employees.isEmpty())
            g.add(Row.row("minecraft:leather_chestplate", "Employees", String.join(", ", d.employees.keySet().stream().map(u -> d.player(u).lastName).toList()), WHITE));

        g.add(Row.section("Donate"));
        g.add(Row.input("Plex to Give", "", Row.confirm("Donate {} Plex?", "It goes into the treasury and can't be taken back.", "Donate", "gov donate {}")));
        return g;
    }

    static List<Row> building(ServerPlayer p, String id) {
        List<Row> b = new ArrayList<>();
        b.add(Row.back("Government", ""));
        if (!PREVIEW || !id.equals("harbor")) {
            b.add(Row.heading("Building", "", WHITE));
            b.add(Row.note("This building isn't set up yet."));
            return b;
        }
        b.add(Row.heading("Harbor Market", "Market", GREY));
        b.add(Row.action("Link a Chest", Row.confirm("Link a Chest?", "Look at a chest or vault inside Harbor Market's plot first. Linked storage is outlined in coral while this menu is open.", "Link It", "gov building harbor link")));

        b.add(Row.section("Alerts"));
        b.add(Row.row("minecraft:iron_ingot", "The shelf is out of Iron Ingots", "12 min ago", RED));

        b.add(Row.section("Checklist"));
        b.add(Row.row("minecraft:lime_dye", "Plot marked out", "4 chunks", GREEN));
        b.add(Row.row("minecraft:lime_dye", "Counter book on a lectern", "Done", GREEN));
        b.add(Row.row("minecraft:lime_dye", "Intake chest", "Done", GREEN));
        b.add(Row.row("minecraft:lime_dye", "Shelf chest", "Done", GREEN));
        b.add(Row.note("Open for business."));

        b.add(Row.section("Low Stock"));
        b.add(Row.row("minecraft:iron_ingot", "Iron Ingot", "0 of a normal 640", RED));
        b.add(Row.row("minecraft:gunpowder", "Gunpowder", "210 of a normal 2,000", CORAL));
        b.add(Row.row("minecraft:oak_log", "Oak Log", "300 of a normal 1,280", CORAL));

        b.add(Row.section("Storage"));
        b.add(Row.row("minecraft:chest", "Intake Chest", "212, 64, -38", WHITE));
        b.add(Row.row("minecraft:chest", "Shelf Chest", "214, 64, -38", WHITE));
        b.add(Row.row("minecraft:barrel", "Vaults", "3 linked", WHITE));

        b.add(Row.section("Manager"));
        b.add(Row.link("minecraft:player_head", "Manager", "Steve_88", WHITE, MenuPayload.PAGE + "b:harbor/manager"));
        b.add(Row.note("Managers link chests and see stock, alerts and the log here. They can't take money or goods."));

        b.add(Row.section("Activity"));
        b.add(Row.row("minecraft:clock", "Steve_88 moved 128 Iron Ingots to a vault", "12 min", GREY));
        b.add(Row.row("minecraft:clock", "Alex sold 64 Oak Logs", "40 min", GREY));
        b.add(Row.row("minecraft:clock", "Steve_88 linked the Shelf Chest", "2 h", GREY));
        b.add(Row.row("minecraft:clock", "Aarion made this plot a Market", "1 day", GREY));

        b.add(Row.button("Remove Building", Row.confirm("Remove Harbor Market?", "The counter book stops working and the chests unlink. Nothing inside them is touched, and the land stays the government's.", "Remove It", "gov building harbor remove")));
        return b;
    }

    static List<Row> newBuilding(ServerPlayer p) {
        List<Row> b = new ArrayList<>();
        b.add(Row.back("Government", ""));
        b.add(Row.heading("New Building", "", WHITE));
        b.add(Row.note("Stand on government land. The connected government chunks around you become the building, and chests or vaults placed inside link themselves."));
        String[][] kinds = {
                {"minecraft:lectern", "Market", "Buys and sells raw materials"},
                {"minecraft:hay_block", "Farmer's Market", "Crops, food and drinks"},
                {"minecraft:gold_block", "Bank", "Deposits, withdrawals and receipts"},
                {"minecraft:barrel", "Warehouse", "Vaults that hold market stock"},
                {"minecraft:oak_boat", "Dock", "Where shipments leave for the Mainland"}};
        for (String[] k : kinds)
            b.add(Row.link(k[0], k[1], k[2], GREY, Row.confirm("Make This Plot a " + k[1] + "?",
                    "The 4 government chunks you're standing in become a " + k[1] + ". You can name it and link chests next.",
                    "Make It a " + k[1], "gov building new " + k[1].toLowerCase(java.util.Locale.ROOT).replace("'", "").replace(' ', '_'))));
        return b;
    }

    static List<Row> manager(ServerPlayer p, String id) {
        PPData d = PPData.get(p.getServer());
        List<Row> b = new ArrayList<>();
        b.add(Row.back("Harbor Market", "b:" + id));
        b.add(Row.heading("Choose a Manager", "", WHITE));
        b.add(Row.note("Only hired employees can manage a building."));
        List<String> names = new ArrayList<>(d.employees.keySet().stream().map(u -> d.player(u).lastName).toList());
        if (PREVIEW && names.isEmpty()) names.addAll(List.of("Steve_88", "Alex", "RiverRat"));
        for (String n : names)
            b.add(Row.link("minecraft:player_head", n, n.equals("Steve_88") ? "Manager now" : "", n.equals("Steve_88") ? GREEN : GREY,
                    Row.confirm("Make " + n + " the Manager?", n + " can link chests, see stock, alerts and the log for Harbor Market. They can't take money or goods.", "Make " + n + " Manager", "gov building " + id + " manager " + n)));
        return b;
    }

    private GovMenu() {}
}

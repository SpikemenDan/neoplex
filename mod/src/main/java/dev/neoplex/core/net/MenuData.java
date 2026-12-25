package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.land.LandRules;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.BountyService;
import dev.neoplex.core.rules.PlacedBounties;
import dev.neoplex.core.rules.ZoneService;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.neoplex.core.net.MenuPayload.Row;
import static dev.neoplex.core.net.MenuPayload.Tab;

/** Builds the Neoplex menu for one player, from the same rules the chat commands use. */
public final class MenuData {
    static final int WHITE = 0xFFFFFF, GREEN = 0x7ED69B, RED = 0xFF6B5E, CORAL = 0xFF8559, GREY = 0xB8B8B8;
    static final String COIN = "minecraft:gold_nugget";

    public static MenuPayload build(ServerPlayer p, int open, String page) { return build(p, open, page, false); }

    /** Only the open tab's heavy contents are built (the client asks again when another tab is picked), unless {@code all}. */
    public static MenuPayload build(ServerPlayer p, int open, String page, boolean all) {
        if (page == null) page = "";
        var server = p.getServer();
        PPData d = PPData.get(server);
        PlayerRecord r = d.player(p.getUUID());
        var eco = Economies.get();
        List<Tab> tabs = new ArrayList<>();

        // Status
        List<Row> st = new ArrayList<>();
        boolean settler = r.status == Status.PROTECTED;
        st.add(Row.heading("Status", Economies.fmt(eco.bank(p.getUUID())), WHITE)); // the count on the folder's corner
        st.add(Row.heading(p.getGameProfile().getName(), settler ? "Settler" : "Drifter", settler ? GREEN : RED));
        st.add(Row.row(COIN, "Bank", Economies.fmt(eco.bank(p.getUUID())), WHITE));
        st.add(Row.row("minecraft:bundle", "Carried", Economies.fmt(eco.carried(p)), WHITE));
        st.add(Row.section(""));
        st.add(Row.row("minecraft:totem_of_undying", settler ? "Insurance per Play Day" : "Insurance", settler ? Economies.fmt(Config.PROTECTION_DAILY_FEE.get()) : "Not insured", settler ? WHITE : GREY));
        st.add(Row.row("minecraft:paper", "Debt", Economies.fmt(Math.max(0, r.debt)), r.debt > 0 ? RED : GREEN));
        List<Row> top = new ArrayList<>(), after = new ArrayList<>();
        if (r.pendingStatus != null) {
            Duration left = Duration.ofMillis(Math.max(0, r.switchAtMillis - System.currentTimeMillis()));
            after.add(Row.row("minecraft:clock", "Becoming " + r.pendingStatus.pretty(), "in " + left.toHours() + "h " + left.toMinutesPart() + "m", CORAL));
            top.add(Row.action("Cancel Switch", Row.confirm("Cancel the Switch?", "You stay " + (settler ? "a Settler" : "a Drifter") + "." + (!settler ? " Your joining fee comes back to your bank." : ""), "Cancel the Switch", "pp status " + (settler ? "settler" : "drifter"))));
        } else {
            int hours = Config.SWITCH_DELAY_HOURS.get();
            long join = Config.PROTECTION_DAILY_FEE.get() * Config.PROTECTION_JOIN_DAYS.get();
            long bank = eco.bank(p.getUUID());
            String when = hours > 0 ? " in " + hours + " hours" : " now";
            top.add(Row.action(settler ? "Switch to Drifter" : "Become a Settler",
                    settler ? Row.confirm("Become a Drifter?", "You stop being insured" + when + ". After that, dying drops what you carry, and your land starts costing " + Economies.fmt(LandRules.plundererFee(server)) + " a day per chunk. You can cancel until then.", "Become a Drifter", "pp status drifter")
                            : Row.confirm("Become a Settler?", "You pay " + Economies.fmt(join) + " now (bank " + Economies.fmt(bank) + " → " + Economies.fmt(bank - join) + "), then " + Economies.fmt(Config.PROTECTION_DAILY_FEE.get()) + " for each day you play. Insurance starts" + when + ", and cancelling before then refunds the " + Economies.fmt(join) + ".", "Pay " + Economies.fmt(join), "pp status settler")));
            if (!settler && join > 0) after.add(Row.note("Joining costs " + Economies.fmt(join) + " now, then " + Economies.fmt(Config.PROTECTION_DAILY_FEE.get()) + " a day played." + (hours > 0 ? " It starts in " + hours + " h, and cancelling before then refunds it." : "")));
        }
        if (r.debt > 0) top.add(Row.action("Pay Debt", Row.confirm("Pay Your Debt?", Economies.fmt(r.debt) + " comes out of your bank (" + Economies.fmt(eco.bank(p.getUUID())) + " → " + Economies.fmt(Math.max(0, eco.bank(p.getUUID()) - r.debt)) + ").", "Pay " + Economies.fmt(r.debt), "pp debt pay " + r.debt)));
        st.addAll(2, top);
        st.addAll(after);
        tabs.add(new Tab("Status", st));

        // Land
        final String landPage = open == 1 ? page : "", govPage = open == 4 ? page : "", adminPage = open == 5 ? page : "";
        tabs.add(new Tab("Land", all || open == 1 ? safe(() -> LandMenu.rows(p, r, landPage)) : List.of()));

        // Bounties
        List<Row> b = new ArrayList<>();
        List<String> placed = PlacedBounties.describe(server);
        String today = BountyService.describe(server).getString();
        int openB = placed.size() + (today.startsWith("No ") ? 0 : 1);
        b.add(Row.heading("Bounties", openB + (openB == 1 ? " Open Bounty" : " Open Bounties"), WHITE));
        b.add(Row.section("Today's Bounty"));
        b.add(Row.note(today));
        b.add(Row.section("Placed by Players"));
        if (placed.isEmpty()) b.add(Row.note("None right now."));
        for (String line : placed) {
            int i = line.indexOf(" on "), j = line.lastIndexOf(": ");
            if (i > 0 && j > i) b.add(Row.row("minecraft:skeleton_skull", line.substring(i + 4, j), line.substring(j + 2), CORAL));
            else b.add(Row.note(line));
        }
        b.add(Row.note("Place one with /bounty place <player> <amount>. It's paid from your bank up front."));
        tabs.add(new Tab("Bounties", b));

        // Prices
        List<Row> pr = new ArrayList<>();
        pr.add(Row.heading("Prices", "", WHITE));
        var held = p.getMainHandItem();
        if (held.isEmpty()) pr.add(Row.note("Hold an item and open the menu to see what the government pays for it."));
        else {
            String id = dev.neoplex.core.market.PriceBook.id(held);
            Warehouse.refresh(server);
            pr.add(Row.row(id, held.getHoverName().getString(), "", WHITE));
            if (Warehouse.importGood(id)) pr.add(Row.row(COIN, "Farmer's market sells it for", Economies.fmt(Warehouse.importPrice(id, 1)), WHITE));
            else if (!Warehouse.traded(id)) pr.add(Row.note("The government doesn't trade this, so players set its price."));
            else {
                boolean food = held.has(DataComponents.FOOD);
                pr.add(Row.row(COIN, "The government pays", Economies.fmt(Warehouse.sellQuote(id, 1)) + " each", GREEN));
                if (Warehouse.stock(id) > 0) pr.add(Row.row(COIN, "It sells for", Economies.fmt(Warehouse.buyQuote(id, 1, food)) + " each", WHITE));
                else pr.add(Row.row(COIN, "It sells for", "None in stock", GREY));
                pr.add(Row.row("minecraft:chest", "In stock", Warehouse.stock(id) + " of a normal " + Math.round(Warehouse.target(id)), WHITE));
                if (!Warehouse.bought(id)) pr.add(Row.note("The government isn't buying it right now."));
            }
        }
        pr.add(Row.button("Open the price board", "economy"));
        tabs.add(new Tab("Prices", pr));

        // Government
        tabs.add(new Tab("Government", all || open == 4 ? safe(() -> GovMenu.rows(p, govPage)) : List.of()));
        if (p.hasPermissions(2)) tabs.add(new Tab("Admin", all || open == 5 ? safe(() -> AdminMenu.rows(p, adminPage)) : List.of()));

        return new MenuPayload(Math.max(0, Math.min(open, tabs.size() - 1)), page, tabs);
    }

    static String roleIcon(Role role) {
        String n = role.pretty.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("president")) return "minecraft:golden_helmet";
        if (n.contains("economist")) return "minecraft:emerald";
        if (n.contains("treasurer")) return "minecraft:gold_ingot";
        if (n.contains("infrastructure")) return "minecraft:iron_pickaxe";
        if (n.contains("sheriff")) return "minecraft:iron_sword";
        if (n.contains("justice") || n.contains("court")) return "minecraft:writable_book";
        return "minecraft:name_tag";
    }

    private MenuData() {}

    /** A tab that fails to build shows a short note instead of breaking the whole menu. */
    static List<Row> safe(java.util.function.Supplier<List<Row>> build) {
        try {
            return build.get();
        } catch (RuntimeException e) {
            dev.neoplex.core.NeoplexCore.LOGGER.error("Neoplex menu page failed", e);
            return new ArrayList<>(List.of(Row.note("This page couldn't load. Try again in a moment.")));
        }
    }

}

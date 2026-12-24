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

    public static MenuPayload build(ServerPlayer p, int open) {
        var server = p.getServer();
        PPData d = PPData.get(server);
        PlayerRecord r = d.player(p.getUUID());
        var eco = Economies.get();
        List<Tab> tabs = new ArrayList<>();

        // Status
        List<Row> st = new ArrayList<>();
        boolean settler = r.status == Status.PROTECTED;
        st.add(Row.heading(p.getGameProfile().getName(), settler ? "Settler" : "Drifter", settler ? GREEN : RED));
        st.add(Row.row(COIN, "Bank", Economies.fmt(eco.bank(p.getUUID())), WHITE));
        st.add(Row.row("minecraft:bundle", "Carried", Economies.fmt(eco.carried(p)), WHITE));
        st.add(Row.row("minecraft:paper", "Debt", r.debt > 0 ? Economies.fmt(r.debt) : "None", r.debt > 0 ? RED : GREEN));
        st.add(Row.row("minecraft:totem_of_undying", "Insurance", settler ? Economies.fmt(Config.PROTECTION_DAILY_FEE.get()) + " a day played" : "Not insured", settler ? WHITE : GREY));
        List<Row> top = new ArrayList<>(), after = new ArrayList<>();
        if (r.pendingStatus != null) {
            Duration left = Duration.ofMillis(Math.max(0, r.switchAtMillis - System.currentTimeMillis()));
            after.add(Row.row("minecraft:clock", "Becoming " + r.pendingStatus.pretty(), "in " + left.toHours() + "h " + left.toMinutesPart() + "m", CORAL));
            top.add(Row.action("Cancel the switch", "pp status " + (settler ? "settler" : "drifter")));
        } else {
            int hours = Config.SWITCH_DELAY_HOURS.get();
            long join = Config.PROTECTION_DAILY_FEE.get() * Config.PROTECTION_JOIN_DAYS.get();
            top.add(Row.action(settler ? "Switch to Drifter" + (hours > 0 ? " (in " + hours + " h)" : "")
                    : "Become a Settler (" + Economies.fmt(join) + ")", "pp status " + (settler ? "drifter" : "settler")));
            if (!settler && join > 0) after.add(Row.note("Joining costs " + Economies.fmt(join) + " now, then " + Economies.fmt(Config.PROTECTION_DAILY_FEE.get()) + " a day played." + (hours > 0 ? " It starts in " + hours + " h, and cancelling before then refunds it." : "")));
        }
        if (r.debt > 0) top.add(Row.action("Pay my debt from the bank", "pp debt pay " + r.debt));
        st.addAll(1, top);
        st.addAll(after);
        tabs.add(new Tab("Status", st));

        // Land
        List<Row> land = new ArrayList<>();
        int plots = Opac.ownedChunks(server, p.getUUID());
        land.add(Row.heading("Land", plots + (plots == 1 ? " plot" : " plots"), WHITE));
        var level = p.serverLevel();
        ChunkPos cp = p.chunkPosition();
        UUID owner = Opac.owner(level, p.blockPosition());
        if (owner != null) {
            String place = dev.neoplex.core.hud.BalanceSidebar.place(p);
            land.add(Row.row("minecraft:filled_map", "This chunk", place, WHITE));
            land.add(Row.row("minecraft:player_head", "Owner", owner.equals(p.getUUID()) ? "You" : dev.neoplex.core.land.LandNames.ownerName(server, owner), owner.equals(p.getUUID()) ? GREEN : WHITE));
            if (owner.equals(p.getUUID())) land.add(Row.note("Rename it with /land name <name>."));
        } else {
            LandRules.Verdict v = LandRules.check(server, p.getUUID(), level, cp.x, cp.z);
            long price = LandRules.price(server, p.getUUID(), level, cp.x, cp.z);
            land.add(Row.row("minecraft:filled_map", "This chunk", "Unclaimed", GREY));
            if (v == LandRules.Verdict.OK) {
                land.add(Row.row(COIN, "Price for you", Economies.fmt(price), CORAL));
                if (r.status == Status.PLUNDERER) land.add(Row.row(COIN, "Drifter land fee", Economies.fmt(LandRules.plundererFee(server)) + " a day", WHITE));
                land.add(Row.button("Claim this chunk for " + Economies.fmt(price), "oclaims claim"));
            } else if (v == LandRules.Verdict.NEEDS_LAND_WARRANT) {
                land.add(Row.row(COIN, "Price with a warrant", Economies.fmt(price), WHITE));
                land.add(Row.note("Drifters need a land warrant from the government to buy land."));
            } else land.add(Row.note(Config.REFUSAL_MESSAGE.get()));
        }
        land.add(Row.note("Each plot you own makes the next one cost more. Land is claimed one chunk at a time, standing in it."));
        tabs.add(new Tab("Land", land));

        // Bounties
        List<Row> b = new ArrayList<>();
        b.add(Row.heading("Bounties", "", WHITE));
        b.add(Row.section("Today's bounty"));
        b.add(Row.note(BountyService.describe(server).getString()));
        List<String> placed = PlacedBounties.describe(server);
        b.add(Row.section("Placed by players"));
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
        List<Row> g = new ArrayList<>();
        Role mine = Government.roleOf(server, p.getUUID());
        g.add(Row.heading("Government", mine != null ? "You: " + mine.pretty : "", CORAL));
        for (Role role : Role.values()) {
            var ids = Government.holders(server, role);
            g.add(Row.row(roleIcon(role), role.pretty, ids.isEmpty() ? "Vacant" : String.join(", ", ids.stream().map(u -> d.player(u).lastName).toList()), ids.isEmpty() ? GREY : WHITE));
        }
        if (!d.employees.isEmpty())
            g.add(Row.row("minecraft:leather_chestplate", "Employees", String.join(", ", d.employees.keySet().stream().map(u -> d.player(u).lastName).toList()), WHITE));
        g.add(Row.note("Donate to the government with /gov donate <amount>. It can't be taken back."));
        tabs.add(new Tab("Government", g));

        return new MenuPayload(Math.max(0, Math.min(open, tabs.size() - 1)), tabs);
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
}

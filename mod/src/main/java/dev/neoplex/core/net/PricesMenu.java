package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.market.PriceBook;
import dev.neoplex.core.market.PriceHistory;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.rules.DeathService;
import dev.neoplex.core.rules.PenaltyMath;
import dev.neoplex.core.rules.Series;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/**
 * The Prices tab: two markets, the items in your inventory and a search box. Picking an item shows what the market
 * pays and charges, the stock against a normal amount, and the last week. Items the other market deals in are greyed out,
 * and items neither trades show the base value that a death counts them at.
 * Pages: "gov" or "farm" (the list), "s:&lt;market&gt;:&lt;text&gt;" (search), "i:&lt;market&gt;:&lt;item id&gt;" (one item).
 */
final class PricesMenu {
    static final String GOV = "gov", FARM = "farm";
    /** Grey, one step off, so the menu knows to fade the item's picture and say where it's sold on hover. */
    static final int ELSEWHERE = 0xB8B8B9;

    static List<Row> rows(ServerPlayer p, String page) {
        Warehouse.refreshIfOlder(p.getServer(), 100);
        if (page.startsWith("i:")) {
            String[] f = page.split(":", 3);
            if (f.length == 3) return item(p, f[1], f[2]);
        }
        if (page.startsWith("s:")) {
            String[] f = page.split(":", 3);
            if (f.length == 3) return search(p, f[1], f[2]);
        }
        return list(p, FARM.equals(page) ? FARM : GOV);
    }

    /** Which market deals in an item: "gov", "farm", or null when neither does. */
    static String market(String id) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item.getDefaultMaxStackSize() <= 1) return null; // the counters only take things that stack
        if (Warehouse.importGood(id) || Warehouse.farmGood(id)) return FARM;
        if (Warehouse.rawGood(id)) return GOV;
        return null;
    }

    static String marketName(String m) { return FARM.equals(m) ? "Farmer's Market" : "Government Market"; }

    private static void top(List<Row> out, String m, String value) {
        out.add(Row.heading("Prices", value, WHITE));
        // buttons on the heading's line are laid out from the right, so the second one named shows first
        out.add(Row.action(FARM.equals(m) ? "\u2022 Farmer's Market" : "Farmer's Market", MenuPayload.PAGE + FARM));
        out.add(Row.action(GOV.equals(m) ? "\u2022 Government Market" : "Government Market", MenuPayload.PAGE + GOV));
    }

    private static List<Row> list(ServerPlayer p, String m) {
        List<Row> out = new ArrayList<>();
        top(out, m, marketName(m));
        out.add(Row.input("Find Any Item", "", "Search", MenuPayload.PAGE + "s:" + m + ":{}"));
        out.add(Row.section("In Your Inventory"));
        Map<String, ItemStack> seen = new LinkedHashMap<>();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            seen.putIfAbsent(PriceBook.id(s), s);
        }
        if (seen.isEmpty()) out.add(Row.note("Your inventory is empty. Search for an item above."));
        List<Row> mine = new ArrayList<>(), other = new ArrayList<>();
        boolean worth = false;
        for (var e : seen.entrySet()) {
            String where = market(e.getKey());
            worth |= where == null;
            (m.equals(where) ? mine : other).add(entry(e.getKey(), e.getValue().getHoverName().getString(), m, where));
        }
        out.addAll(mine);
        out.addAll(other);
        if (!seen.isEmpty()) out.add(Row.note("Click an item to see its price, stock and the last 7 days. Greyed-out items are sold somewhere else."));
        if (worth) out.add(Row.note("\"Worth\" isn't a price. No market buys that item, and it's the value a death counts it at."));
        return out;
    }

    /**
     * One item in a list: a link when this market deals in it, a link with its base value when neither does, otherwise
     * a greyed line saying where it's sold.
     */
    private static Row entry(String id, String name, String m, String where) {
        if (m.equals(where)) return Row.link(id, name, shortPrice(id), GREEN, MenuPayload.PAGE + "i:" + m + ":" + id);
        if (where == null) return Row.link(id, name, "Worth " + worth(DeathService.unitValue(id)), GREY, MenuPayload.PAGE + "i:" + m + ":" + id);
        return Row.row(id, name, "Sold at the " + marketName(where), ELSEWHERE);
    }

    /** A value that can be a fraction of a Plex: "40 Plex", "2.5 Plex", "0.25 Plex". */
    static String worth(double v) {
        String n = PenaltyMath.shortNumber(v);
        return n + " " + (n.equals("1") ? Config.CURRENCY_SINGULAR.get() : Config.CURRENCY_NAME.get());
    }

    /** An item neither market trades: what it's worth when someone dies with it, and that nobody pays that for it. */
    private static void untraded(List<Row> out, ItemStack s, String id) {
        boolean coin = Economies.coins().containsKey(id); // coins count as cash, which has its own share
        double percent = coin ? Config.DEATH_CASH_PERCENT.get() : Config.DEATH_CARRIED_PERCENT.get();
        out.add(Row.row(COIN, "Its Value", worth(DeathService.unitValue(id)) + (s.getMaxStackSize() > 1 ? " Each" : ""), WHITE));
        String dying = percent <= 0 ? "Dying with it costs nothing."
                : "If you die as a Settler, you pay " + PenaltyMath.shortNumber(percent) + "% of its value.";
        out.add(Row.note((coin ? "This is money. " : "Neither market buys this. ") + dying));
        if (percent > 0 && DeathService.countsContents(s)) out.add(Row.note("What's inside it counts too."));
    }

    private static String shortPrice(String id) {
        if (Warehouse.importGood(id)) return "Costs " + Economies.fmt(Warehouse.importPrice(id, 1));
        if (!Warehouse.bought(id)) return "Not Buying";
        long one = Warehouse.sellQuote(id, 1);
        return one > 0 ? "Pays " + Economies.fmt(one) : "Pays " + Economies.fmt(Warehouse.sellQuote(id, 64)) + " per 64";
    }

    private static List<Row> search(ServerPlayer p, String m, String text) {
        List<Row> out = new ArrayList<>();
        top(out, m, marketName(m));
        out.add(Row.back("Prices", m));
        out.add(Row.input("Find Any Item", text, "Search", MenuPayload.PAGE + "s:" + m + ":{}"));
        String q = text.toLowerCase(Locale.ROOT).trim();
        List<Row> mine = new ArrayList<>(), other = new ArrayList<>();
        int found = 0;
        if (q.length() >= 2) {
            for (ResourceLocation key : BuiltInRegistries.ITEM.keySet()) {
                var item = BuiltInRegistries.ITEM.get(key);
                if (item == Items.AIR) continue;
                String id = key.toString();
                String name = new ItemStack(item).getHoverName().getString();
                if (!name.toLowerCase(Locale.ROOT).contains(q) && !key.getPath().replace('_', ' ').contains(q)) continue;
                String where = market(id);
                if (where == null && found > 40) continue; // untraded items only fill a short list
                (m.equals(where) ? mine : other).add(entry(id, name, m, where));
                if (++found >= 120) break;
            }
        }
        out.add(Row.section(q.length() < 2 ? "Type at Least Two Letters" : mine.isEmpty() && other.isEmpty() ? "Nothing Found" : "Results"));
        out.addAll(mine.subList(0, Math.min(40, mine.size())));
        out.addAll(other.subList(0, Math.min(20, other.size())));
        return out;
    }

    private static List<Row> item(ServerPlayer p, String m, String id) {
        var server = p.getServer();
        List<Row> out = new ArrayList<>();
        top(out, m, marketName(m));
        out.add(Row.back("Prices", m));
        var it = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(id));
        if (it == null || it == Items.AIR) { out.add(Row.note("That item doesn't exist.")); return out; }
        ItemStack s = new ItemStack(it);
        out.add(Row.section(s.getHoverName().getString()));
        String where = market(id);
        if (where == null) { untraded(out, s, id); return out; }
        if (!where.equals(m)) out.add(Row.note("This is sold at the " + marketName(where) + "."));
        if (Warehouse.importGood(id)) {
            out.add(Row.row(COIN, "The Farmer's Market Sells It For", Economies.fmt(Warehouse.importPrice(id, 1)) + " Each", WHITE));
            out.add(Row.note("It comes from the Mainland, so the market sells it but never buys it."));
            return out;
        }
        boolean food = s.has(DataComponents.FOOD);
        long stock = Warehouse.stock(id), normal = Math.max(1, Math.round(Warehouse.target(id)));
        long one = Warehouse.sellQuote(id, 1);
        if (Warehouse.bought(id)) out.add(Row.row(COIN, "The Market Pays", one > 0 ? Economies.fmt(one) + " Each" : Economies.fmt(Warehouse.sellQuote(id, 64)) + " per 64", GREEN));
        else out.add(Row.row(COIN, "The Market Pays", "Not Buying Right Now", GREY));
        out.add(Row.row(COIN, "It Sells For", stock > 0 ? Economies.fmt(Warehouse.buyQuote(id, 1, food)) + " Each" : "None in Stock", stock > 0 ? WHITE : GREY));
        out.add(Row.row("minecraft:chest", "In Stock", stock + " of a Normal " + normal, WHITE));
        out.add(Row.bar(stock, normal));
        Series h = PPData.get(server).hourly.get(id);
        out.add(Row.section("Last 7 Days"));
        if (h == null || h.size() < 2) out.add(Row.note("Not enough trading yet to draw a chart."));
        else {
            StringBuilder b = new StringBuilder();
            long now = PriceHistory.hourNow();
            for (long hr = now - PriceHistory.HOURS_KEPT + 1; hr <= now; hr += 2) { // every second hour: 84 points
                double v = h.at(hr);
                if (b.length() > 0) b.append(',');
                b.append(v > 0 ? String.format(Locale.ROOT, "%.2f", v) : "");
            }
            out.add(Row.chart(b.toString()));
            double ch = PriceHistory.change24h(server, id);
            if (!Double.isNaN(ch)) out.add(Row.note(String.format(Locale.ROOT, "%s%.0f%% in the last 24 hours. Prices fall when the market holds a lot and rise when it's short.", ch >= 0 ? "+" : "", ch)));
        }
        return out;
    }

    private PricesMenu() {}
}

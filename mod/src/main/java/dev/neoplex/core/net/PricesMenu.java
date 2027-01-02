package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.market.MarketList;
import dev.neoplex.core.market.PriceBook;
import dev.neoplex.core.market.PriceHistory;
import dev.neoplex.core.market.Vintage;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.rules.DeathService;
import dev.neoplex.core.rules.PenaltyMath;
import dev.neoplex.core.rules.Series;
import dev.neoplex.core.rules.StockMath;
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
 * The Prices tab: a page for each market with everything it trades by type (most valuable first), a search box, and what you carry. Picking an
 * item shows what the market pays and charges, the stock against a normal amount, and the last week. In your inventory,
 * items the other market deals in are greyed out, and items neither trades show the base value a death counts them at.
 * Pages: "gov" or "farm" (the list), "t:&lt;market&gt;:&lt;type&gt;" (one type), "m:&lt;market&gt;" (your inventory), "s:&lt;market&gt;:&lt;text&gt;" (search), "shipping:&lt;market&gt;" and "economy:&lt;market&gt;" (in ShipMenu), "i:&lt;market&gt;:&lt;item id&gt;" (one item).
 */
final class PricesMenu {
    static final String GOV = MarketList.GOV, FARM = MarketList.FARM;
    /** Grey, one step off, so the menu knows to fade the item's picture and say where it's sold on hover. */
    static final int ELSEWHERE = 0xB8B8B9;

    static List<Row> rows(ServerPlayer p, String page) {
        Warehouse.refreshIfOlder(p.getServer(), 100);
        if (page.startsWith("i:")) {
            String[] f = page.split(":", 3);
            if (f.length == 3) return item(p, f[1], f[2]);
        }
        if (page.startsWith("t:")) {
            String[] f = page.split(":", 3);
            if (f.length == 3) return type(FARM.equals(f[1]) ? FARM : GOV, f[2]);
        }
        if (page.startsWith("s:")) {
            String[] f = page.split(":", 3);
            if (f.length == 3) return search(p, f[1], f[2]);
        }
        if (page.equals("m:" + GOV) || page.equals("m:" + FARM)) return inventory(p, page.substring(2));
        String market = page.endsWith(":" + FARM) ? FARM : GOV; // the one to go back to
        if (page.startsWith(ShipMenu.SHIPPING + ":")) return ShipMenu.shipping(p, market);
        if (page.startsWith(ShipMenu.ECONOMY + ":")) return ShipMenu.economy(p, market);
        return list(p, FARM.equals(page) ? FARM : GOV);
    }

    /** Which market deals in an item: "gov", "farm", or null when neither does. */
    static String market(String id) { return MarketList.market(id); }

    static String marketName(String m) { return FARM.equals(m) ? "Farmer's Market" : "Government Market"; }

    private static void top(List<Row> out, String m) {
        out.add(Row.heading("Prices", "", WHITE));
        choices(out, m, "");
    }

    /** The two markets on the heading's line; {@code at} comes before "gov" or "farm" in the page each opens. */
    static void choices(List<Row> out, String m, String at) {
        // buttons on the heading's line are laid out from the right, so the second one named shows first
        out.add(Row.action(FARM.equals(m) ? "\u2022 Farmer's Market" : "Farmer's Market", MenuPayload.PAGE + at + FARM));
        out.add(Row.action(GOV.equals(m) ? "\u2022 Government Market" : "Government Market", MenuPayload.PAGE + at + GOV));
    }

    /** The most rows a page can hold: games drop anything after 200. */
    private static final int MOST = 190;

    /** Everything this market trades, by type: a box of slots for each, like the inside of a chest. */
    private static List<Row> list(ServerPlayer p, String m) {
        List<Row> out = new ArrayList<>();
        top(out, m);
        out.add(Row.input("Search", "", "Find", MenuPayload.PAGE + "s:" + m + ":{}"));
        out.add(Row.link("minecraft:chest", "Your Inventory", "", GREY, MenuPayload.PAGE + "m:" + m));
        out.add(Row.link("minecraft:oak_boat", "Shipping", "", GREY, MenuPayload.PAGE + ShipMenu.SHIPPING + ":" + m));
        out.add(Row.link("minecraft:gold_ingot", "Economy", "", GREY, MenuPayload.PAGE + ShipMenu.ECONOMY + ":" + m));
        out.add(Row.section(""));
        Map<MarketList.Type, List<MarketList.Entry>> types = new LinkedHashMap<>();
        for (var e : MarketList.of(m)) types.computeIfAbsent(e.type(), t -> new ArrayList<>()).add(e);
        types.forEach((t, es) -> out.add(Row.link(slots(es), t.title, String.valueOf(es.size()), GREY, MenuPayload.PAGE + "t:" + m + ":" + t.name())));
        return out;
    }

    /** A type's items and what each costs, for as many as trade at once, for the menu to draw as slots. */
    private static String slots(List<MarketList.Entry> es) {
        StringBuilder b = new StringBuilder(MenuPayload.SLOTS);
        for (var e : es) b.append(dev.neoplex.core.rules.MarketGroups.encodeSlotKey(e.id(), e.group(), e.members())).append('=').append(price(e.id())).append(';');
        return b.toString();
    }

    /** One type of item, the most valuable first (older games open this; newer ones show it on the first page). */
    private static List<Row> type(String m, String type) {
        List<Row> out = new ArrayList<>();
        top(out, m);
        out.add(Row.back("Prices", m));
        for (var e : MarketList.of(m)) {
            if (!e.type().name().equals(type)) continue;
            if (out.size() == 4) out.add(Row.section(e.type().title));
            if (out.size() == MOST) { out.add(Row.note("Search for the rest.")); break; }
            out.add(entry(e.id(), e.isGroup() ? e.group() : name(e.id()), m, m));
        }
        return out;
    }

    private static String name(String id) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))).getHoverName().getString(); }

    /** What you carry: what this market pays for it, where else it's sold, or what it's worth when nobody trades it. */
    private static List<Row> inventory(ServerPlayer p, String m) {
        List<Row> out = new ArrayList<>();
        top(out, m);
        out.add(Row.back("Prices", m));
        out.add(Row.section("Your Inventory"));
        Map<String, ItemStack> seen = new LinkedHashMap<>();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            seen.putIfAbsent(PriceBook.id(s), s);
        }
        if (seen.isEmpty()) out.add(Row.note("Nothing."));
        List<Row> mine = new ArrayList<>(), other = new ArrayList<>();
        boolean worth = false;
        for (var e : seen.entrySet()) {
            String where = market(e.getKey());
            worth |= where == null;
            (m.equals(where) ? mine : other).add(entry(e.getKey(), e.getValue().getHoverName().getString(), m, where));
        }
        out.addAll(mine);
        out.addAll(other);
        if (worth) out.add(Row.note("\"Worth\" is what a death counts it at, not a price."));
        return out;
    }

    /**
     * One item in a list: a link when this market deals in it, a link with its base value when neither does, otherwise
     * a greyed line saying where it's sold.
     */
    private static Row entry(String id, String name, String m, String where) {
        if (m.equals(where)) return Row.link(id, name, price(id), WHITE, MenuPayload.PAGE + "i:" + m + ":" + id);
        if (where == null) return Row.link(id, name, "Worth " + worth(DeathService.unitValue(id)), GREY, MenuPayload.PAGE + "i:" + m + ":" + id);
        return Row.row(id, name, "Sold at the " + marketName(where), ELSEWHERE);
    }

    /** A value that can be a fraction of a Plex: "40 Plex", "2.5 Plex", "0.25 Plex", with 2 decimals at most. */
    static String worth(double v) {
        String n = StockMath.each(v);
        return n + " " + (n.equals("1") ? Config.CURRENCY_SINGULAR.get() : Config.CURRENCY_NAME.get());
    }

    /** An item neither market trades: what it's worth when someone dies with it, and that nobody pays that for it. */
    private static void untraded(List<Row> out, ItemStack s, String id) {
        boolean coin = Economies.coins().containsKey(id); // coins count as cash, which has its own share
        double percent = coin ? Config.DEATH_CASH_PERCENT.get() : Config.DEATH_CARRIED_PERCENT.get();
        out.add(Row.row(COIN, "Its Value", worth(DeathService.unitValue(id)) + (s.getMaxStackSize() > 1 ? " Each" : ""), WHITE));
        String dying = percent <= 0 ? "Dying with it costs nothing."
                : "If you die as a Settler, you pay " + PenaltyMath.shortNumber(percent) + "% of its value.";
        out.add(Row.note((coin ? "This is money. " : dev.neoplex.core.market.Warehouse.otherForm(id).isEmpty() ? "Neither market buys this. " : "Sold " + dev.neoplex.core.market.Warehouse.otherForm(id) + ". ") + dying));
        if (percent > 0 && DeathService.countsContents(s)) out.add(Row.note("What's inside it counts too."));
    }

    /** What a list says an item costs: "64 for 16 Plex", or the price of one when they trade one at a time. */
    private static String price(String id) {
        int n = MarketList.bundle(id);
        return n > 1 ? bundled(n, (long) StockMath.shown(one(id), n)) : worth(one(id));
    }

    /** What one costs now, fractions and all. */
    private static double one(String id) { return Warehouse.importGood(id) ? Warehouse.importPrice(id, 64) / 64.0 : Warehouse.price(id); }

    /** "8 for 17 Plex", or "119 Plex" when they trade one at a time. */
    private static String bundled(int n, long price) { return (n > 1 ? n + " for " : "") + Economies.fmt(price); }

    private static List<Row> search(ServerPlayer p, String m, String text) {
        List<Row> out = new ArrayList<>();
        top(out, m);
        out.add(Row.back("Prices", m));
        out.add(Row.input("Search", text, "Find", MenuPayload.PAGE + "s:" + m + ":{}"));
        String q = text.toLowerCase(Locale.ROOT).trim();
        List<Row> mine = new ArrayList<>(), other = new ArrayList<>();
        if (q.length() >= 2)
            for (String at : new String[] {GOV, FARM})
                for (var e : MarketList.of(at)) {
                    boolean match = e.isGroup() && e.group().toLowerCase(Locale.ROOT).contains(q);
                    if (!match) for (String mid : e.members()) {
                        if (name(mid).toLowerCase(Locale.ROOT).contains(q) || mid.substring(mid.indexOf(':') + 1).replace('_', ' ').contains(q)) {
                            match = true;
                            break;
                        }
                    }
                    if (match) (m.equals(at) ? mine : other).add(entry(e.id(), e.isGroup() ? e.group() : name(e.id()), m, at));
                }
        out.add(Row.section(q.length() < 2 ? "Type at Least Two Letters" : mine.isEmpty() && other.isEmpty() ? "Neither Market Trades That" : "Results"));
        out.addAll(mine.subList(0, Math.min(40, mine.size())));
        out.addAll(other.subList(0, Math.min(20, other.size())));
        return out;
    }

    private static List<Row> item(ServerPlayer p, String m, String id) {
        List<Row> out = new ArrayList<>();
        top(out, m);
        out.add(Row.back("Prices", m));
        about(out, p, m, id);
        return out;
    }

    /** One item's prices, stock and last week. */
    static void about(List<Row> out, ServerPlayer p, String m, String id) {
        var server = p.getServer();
        String pool = Warehouse.pool(id);
        var it = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(pool));
        if (it == null || it == Items.AIR) { out.add(Row.note("That item doesn't exist.")); return; }
        ItemStack s = new ItemStack(it);
        var grp = Warehouse.groupOf(pool);
        out.add(Row.section(grp != null ? grp.name() : s.getHoverName().getString()));
        if (grp != null) {
            List<String> names = new ArrayList<>();
            for (String mid : grp.members()) names.add(name(mid));
            out.add(Row.note("Includes: " + String.join(", ", names) + " (shared stock and price; pick any in-stock variant when buying)."));
        }
        String where = market(pool);
        if (where == null) { untraded(out, s, id); return; }
        if (!where.equals(m)) out.add(Row.note("This is sold at the " + marketName(where) + "."));
        int bundle = MarketList.bundle(pool); // how many trade at once
        if (Warehouse.importGood(pool)) {
            out.add(Row.row(COIN, "The Market Sells", bundled(bundle, Warehouse.importPrice(pool, bundle)), WHITE));
            out.add(Row.note("The market never buys this."));
            return;
        }
        boolean food = s.has(DataComponents.FOOD);
        long stock = Warehouse.stock(pool), normal = Math.max(1, Math.round(Warehouse.target(pool)));
        out.add(Row.chart(week(PPData.get(server).hourly.get(pool), one(pool)), bundle)); // first, so it shows without scrolling
        long pays = Warehouse.bought(pool) ? Warehouse.sellQuote(pool, bundle) : 0;
        out.add(Row.row(COIN, "The Market Pays", pays > 0 ? bundled(bundle, pays) : "Not Buying Right Now", pays > 0 ? GREEN : GREY));
        out.add(Row.row(COIN, "The Market Sells", stock >= bundle ? bundled(bundle, Warehouse.buyQuote(pool, bundle, food)) : "None in Stock", stock >= bundle ? WHITE : GREY));
        int[] vintages = Vintage.listed(pool);
        if (vintages.length > 0) out.add(Row.vintages(Vintage.about(), vintages, Vintage.pays(pool, vintages)));
        out.add(Row.row("minecraft:chest", "In Stock", StockMath.amount(stock, s.getMaxStackSize()), WHITE));
        out.add(Row.row("minecraft:chest", "Normal Stock", StockMath.amount(normal, s.getMaxStackSize()), WHITE));
        out.add(Row.bar(stock, normal));
        double ch = PriceHistory.change24h(server, pool);
        if (!Double.isNaN(ch)) out.add(Row.row("minecraft:clock", "Last 24 Hours", String.format(Locale.ROOT, "%s%.0f%%", ch >= 0 ? "+" : "", ch), WHITE));
    }

    /** The price every second hour of the last 7 days (84 points), empty before the first one known; today's alone when none is. */
    private static String week(Series h, double now) {
        StringBuilder b = new StringBuilder();
        long to = PriceHistory.hourNow();
        for (long hr = to - PriceHistory.HOURS_KEPT + 2; hr <= to; hr += 2) {
            double v = hr == to ? now : h == null || h.size() == 0 || hr < h.bucket(0) ? 0 : h.at(hr);
            b.append(v > 0 ? String.format(Locale.ROOT, "%.3f", v) : "").append(hr < to - 1 ? "," : "");
        }
        return b.toString();
    }

    private PricesMenu() {}
}

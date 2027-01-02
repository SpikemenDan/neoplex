package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.PriceIndex;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.market.PriceHistory;
import dev.neoplex.core.market.Shipping;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.rules.Series;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** Shipping: the Prices tab's page for everyone, the officials' docks and an admin's trade ports. Also the economy at a glance. */
final class ShipMenu {
    static final String SHIPPING = "shipping", ECONOMY = "economy", DOCKS = "docks", PORTS = "ports";

    /** The most rows of one list on a page. */
    private static final int MOST = 60;

    static List<Row> shipping(ServerPlayer p, String market) {
        var server = p.server;
        List<Row> rows = new ArrayList<>(List.of(Row.back("Prices", market), Row.section("Shipping")));
        var docks = Shipping.docks(server);
        List<Row> mine = new ArrayList<>(), all = new ArrayList<>();
        for (String k : docks.getAllKeys()) {
            CompoundTag d = docks.getCompound(k);
            boolean yours = d.getUUID("owner").equals(p.getUUID());
            (yours ? mine : all).add(Row.row(yours ? "minecraft:barrel" : "minecraft:player_head", yours ? d.getString("port") : d.getString("name"), (yours ? "" : d.getString("port") + " · ") + at(k, p), WHITE));
        }
        if (!mine.isEmpty()) { rows.add(Row.section(mine.size() == 1 ? "Your Dock" : "Your Docks")); rows.addAll(mine); }
        rows.add(Row.section("Trade Ports"));
        var ports = Shipping.ports(server).stream().filter(x -> !x.closed()).toList();
        if (ports.isEmpty()) rows.add(Row.note("None yet."));
        for (var x : ports) rows.add(Row.row("minecraft:oak_boat", x.name(), "Pays " + percent(x.pay()) + " · " + at(x.key(), p) + closing(x), WHITE));
        rows.add(Row.section("Left to Ship Today"));
        var left = new ArrayList<>(Shipping.manifest(server).entrySet());
        left.sort(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey()));
        if (left.isEmpty()) rows.add(Row.note("Nothing."));
        for (var e : left.subList(0, Math.min(MOST, left.size()))) rows.add(Row.row(e.getKey(), name(e.getKey()), String.format(Locale.ROOT, "%,d", e.getValue()), WHITE));
        if (left.size() > MOST) rows.add(Row.note("And " + (left.size() - MOST) + " more."));
        var contracts = dev.neoplex.core.market.Contracts.active(server);
        if (!contracts.isEmpty()) {
            rows.add(Row.section("Industrial Contracts"));
            for (var c : contracts) {
                String tag = c.complete() ? "Done" : c.delivered() + "/" + c.needed() + " · " + Economies.fmt(c.payPerUnit()) + " ea";
                rows.add(Row.row(c.itemId(), name(c.itemId()), tag, c.complete() ? GREEN : WHITE));
            }
        }
        if (!all.isEmpty()) rows.add(Row.section("Other Docks"));
        rows.addAll(all.subList(0, Math.min(MOST, all.size())));
        return rows;
    }

    private static String closing(Shipping.Port x) {
        if (x.retireAt() == 0) return "";
        long days = Math.ceilDiv(x.retireAt() - System.currentTimeMillis(), 86_400_000L);
        return " · Closes in " + days + (days == 1 ? " Day" : " Days");
    }

    /** "1200, -400", with the dimension when it isn't the one they're in. */
    private static String at(String key, ServerPlayer p) {
        BlockPos b = Warehouse.pos(key);
        String dim = key.split("\\|")[0];
        return b.getX() + ", " + b.getZ() + (dim.equals(p.serverLevel().dimension().location().toString()) ? "" : " in " + dimension(dim));
    }

    static String dimension(String dim) {
        return switch (dim) { case "minecraft:overworld" -> "the Overworld"; case "minecraft:the_nether" -> "the Nether"; case "minecraft:the_end" -> "the End"; default -> dim.substring(dim.indexOf(':') + 1).replace('_', ' '); };
    }

    private static String percent(double v) { return Math.round(v * 100) + "%"; }

    static String name(String id) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))).getHoverName().getString(); }

    // ---- The economy ----

    static List<Row> economy(ServerPlayer p, String market) {
        var server = p.server;
        List<Row> rows = new ArrayList<>(List.of(Row.back("Prices", market), Row.section("Economy")));
        double now = PriceHistory.index(server), day = PriceHistory.change24h(server, PriceHistory.ECONOMY);
        rows.add(Row.section("Price Level"));
        rows.add(Row.chart(week(PPData.get(server).hourly.get(PriceHistory.ECONOMY), now), -1));
        rows.add(Row.row("minecraft:clock", "Now", level(now), WHITE));
        rows.add(Row.row("minecraft:clock", "Average of " + Config.INDEX_AVERAGE_DAYS.get() + " Days", level(PriceIndex.average(server)), WHITE));
        if (!Double.isNaN(day)) rows.add(Row.row("minecraft:clock", "Last 24 Hours", String.format(Locale.ROOT, "%s%.0f%%", day >= 0 ? "+" : "", day), WHITE));
        long[] m = Treasury.positions(server);
        rows.add(Row.half("Money"));
        rows.add(Row.row("minecraft:gold_ingot", "Treasury", Economies.fmt(m[0]), WHITE));
        rows.add(Row.row(COIN, "Banks", Economies.fmt(m[1]), WHITE));
        rows.add(Row.row("minecraft:bundle", "Coins", Economies.fmt(m[2]), WHITE));
        rows.add(Row.row("minecraft:paper", "Debt Owed", Economies.fmt(m[3]), WHITE));
        rows.add(Row.half("Activity"));
        rows.add(Row.row("minecraft:emerald", "Traded Today", Economies.fmt(PriceHistory.volume24h(server)), WHITE));
        rows.add(Row.row("minecraft:barrel", "Markets", full(), WHITE));
        rows.add(Row.row("minecraft:iron_pickaxe", "Government Pay", Economies.fmt(Government.wageNow(server)) + " an Hour", WHITE));
        return rows;
    }

    static String full() { return !Warehouse.isOpen() ? "Closed" : 100L * Warehouse.slotsUsed() / Math.max(1, Warehouse.slotsTotal()) + "% Full"; }

    /** 100 is the normal level. */
    private static String level(double index) {
        long off = Math.round(index) - 100;
        return off == 0 ? "Normal" : Math.abs(off) + "% " + (off > 0 ? "Above" : "Below") + " Normal";
    }

    private static String week(Series h, double now) {
        StringBuilder b = new StringBuilder();
        long to = PriceHistory.hourNow();
        for (long hr = to - PriceHistory.HOURS_KEPT + 2; hr <= to; hr += 2) {
            double v = hr == to ? now : h == null || h.size() == 0 || hr < h.bucket(0) ? 0 : h.at(hr);
            b.append(v > 0 ? String.format(Locale.ROOT, "%.1f", v) : "").append(hr < to - 1 ? "," : "");
        }
        return b.toString();
    }

    // ---- Docks, for those who give them out ----

    static boolean givesDocks(ServerPlayer p) { return Government.has(p.server, p.getUUID(), Role.PRESIDENT, Role.MINISTER); }

    /** "docks" lists them; "docks:give" picks who gets the container they're looking at. */
    static List<Row> docks(ServerPlayer p, String page) {
        var server = p.server;
        var docks = Shipping.docks(server);
        BlockPos seen = looking(p);
        String key = seen == null ? "" : Warehouse.key(p.serverLevel(), seen), port = seen == null ? null : Shipping.portAt(server, p.serverLevel(), seen);
        boolean fits = port != null && Warehouse.handler(server, key) != null;
        if (fits && PlayerPicker.owns(page, DOCKS + ":give")) {
            List<Row> rows = new ArrayList<>(List.of(Row.back("Docks", DOCKS), Row.section("Give This Dock")));
            String had = docks.contains(key) ? docks.getCompound(key).getString("name") : null;
            rows.addAll(PlayerPicker.rows(p, page, true, k -> new PlayerPicker.Choice(k.name().equals(had) ? "Has It" : "", GREEN, k.name().equals(had) ? "" : Row.confirm("Give " + k.name() + " This Dock?",
                    "It's the container you're looking at in " + port + "." + (had == null ? "" : " It stops being " + had + "'s."), "Give It", "gov dock add " + k.id() + " " + seen.getX() + " " + seen.getY() + " " + seen.getZ()))));
            return rows;
        }
        List<Row> rows = new ArrayList<>(List.of(Row.back("Government", ""), Row.section("Docks")));
        if (fits) rows.add(Row.action("Give a Dock", MenuPayload.PAGE + DOCKS + ":give"));
        if (docks.isEmpty()) rows.add(Row.note("None yet."));
        int shown = 0;
        for (String k : docks.getAllKeys()) {
            if (shown++ == MOST) { rows.add(Row.note("And " + (docks.size() - MOST) + " more.")); break; }
            CompoundTag d = docks.getCompound(k);
            String name = d.getString("name");
            rows.add(Row.row("minecraft:player_head", name, d.getString("port") + " · " + at(k, p), WHITE));
            rows.add(Row.button("Remove " + name, Row.confirm("Remove " + name + "'s Dock?", "Goods put in it at " + d.getString("port") + " don't ship any more. What's inside stays.", "Remove", "gov dock close " + k)));
        }
        if (!fits) rows.add(Row.note("To give one out, look at a container in a trade port and open this page."));
        return rows;
    }

    private static BlockPos looking(ServerPlayer p) {
        return p.pick(6, 0, false) instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK ? b.getBlockPos() : null;
    }

    // ---- Trade ports, on the Admin tab ----

    static List<Row> ports(ServerPlayer p) {
        List<Row> rows = new ArrayList<>(List.of(Row.back("Admin", ""), Row.section("Trade Ports")));
        for (var x : Shipping.ports(p.server)) {
            rows.add(Row.row("minecraft:oak_boat", x.name(), at(x.key(), p) + (x.closed() ? " · Closed" : closing(x)), WHITE));
            rows.add(Row.button("Remove " + x.name(), Row.confirm("Remove " + x.name() + "?", "Its docks stop shipping right away.", "Remove", "ppadmin port remove " + x.name())));
            if (x.retireAt() == 0) rows.add(Row.button("Close " + x.name(), Row.confirm("Close " + x.name() + "?", "It works for " + Config.PORT_RETIRE_DAYS.get() + " more days, and everyone is told.", "Close It", "ppadmin port retire " + x.name())));
        }
        rows.add(Row.section("New Port Where You Stand"));
        rows.add(Row.input("Name, One Word", "", "Add", Row.confirm("Add {} Here?", "It covers " + Config.PORT_RADIUS.get() + " blocks around you, and pays crews " + percent(Shipping.payRate(p.blockPosition())) + ".", "Add It", "ppadmin port add {}")));
        return rows;
    }

    private ShipMenu() {}
}

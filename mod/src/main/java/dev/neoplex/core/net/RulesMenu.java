package dev.neoplex.core.net;

import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Policy;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.market.MarketList;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.rules.ItemTargets;
import dev.neoplex.core.rules.PickList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/**
 * Rule changes: the ones a justice has approved, which the person named can make once, and for a justice the way to a new one.
 * Pages: "rules", "rules:new" (which setting), "rules:goods" (which item), "rules:set:KEY", "rules:good:ITEM", and "rules:to:KEY VALUE" (who makes it).
 */
final class RulesMenu {
    private static final String BASE = "rules", NEW = "rules:new", GOODS = "rules:goods", SET = "rules:set:", GOOD = "rules:good:", TO = "rules:to:";

    static boolean owns(String page) { return page.equals(BASE) || page.startsWith(BASE + ":"); }

    private static boolean court(ServerPlayer p) { return Government.can(p.server, p.getUUID(), Role.Perm.COURT); }

    /** Anyone can see what was approved, as with /handle; it's only listed while there is something. */
    static void link(List<Row> rows, ServerPlayer p) {
        var open = Policy.open(p.server);
        long mine = open.stream().filter(o -> o.to().equals(p.getUUID())).count();
        if (!open.isEmpty() || court(p)) rows.add(Row.link("minecraft:compass", "Rule Changes", mine > 0 ? mine + " for You" : open.isEmpty() ? "None" : String.valueOf(open.size()), mine > 0 ? CORAL : GREY, MenuPayload.PAGE + BASE));
    }

    static List<Row> rows(ServerPlayer p, String page) {
        if (page.equals(BASE) || !court(p)) return open(p);
        if (PlayerPicker.owns(page, GOODS)) return goods(page);
        if (page.startsWith(SET)) return setting(page.substring(SET.length()));
        if (page.startsWith(GOOD)) return good(page.substring(GOOD.length()));
        if (page.startsWith(TO)) return who(p, page);
        return settings(page);
    }

    private static List<Row> open(ServerPlayer p) {
        List<Row> rows = new ArrayList<>(List.of(Row.back("Government", ""), Row.section("Rule Changes")));
        if (court(p)) rows.add(Row.action("Approve One", MenuPayload.PAGE + NEW));
        var open = Policy.open(p.server);
        if (open.isEmpty()) rows.add(Row.note("None waiting."));
        for (var o : open) {
            String[] t = text(o.setting(), o.value());
            rows.add(Row.row(t[2], t[0], t[1] + " · " + o.toName(), WHITE));
            if (court(p)) rows.add(Row.button("Withdraw " + t[0], Row.confirm("Withdraw This Change?", t[0] + ": " + t[1] + ". " + o.toName() + " can't make it any more.", "Withdraw", "handle revoke " + o.id())));
            if (o.to().equals(p.getUUID())) rows.add(Row.button("Use " + t[0], Row.confirm("Make This Change?", t[0] + ": " + now(o.setting(), o.value()) + t[1] + ". It's for everyone, right away, and only once.", "Make It", "handle use " + o.id())));
        }
        return rows;
    }

    /** A change in words: what it's about, what it becomes, and an icon. */
    private static String[] text(String setting, String value) {
        if (Policy.ACTIONS.stream().noneMatch(a -> a.equalsIgnoreCase(setting))) { String[] a = about(setting); return new String[] {a[0], onOff(value), a[1]}; }
        String[] v = value.trim().split("\\s+");
        String to = v.length > 1 ? v[1].equalsIgnoreCase("auto") ? "Automatic" : v[1] : "";
        return switch (Policy.ACTIONS.stream().filter(a -> a.equalsIgnoreCase(setting)).findFirst().orElse("")) {
            case Policy.STOP -> new String[] {name(v[0]), "Stop Buying", v[0]};
            case Policy.RESUME -> new String[] {name(v[0]), "Buy Again", v[0]};
            case Policy.TARGET_PRICE -> new String[] {name(v[0]) + " Price", to, v[0]};
            default -> new String[] {name(v[0]) + " Normal Stock", to, v[0]};
        };
    }

    /** Its name, icon and what it does. Warrants call some settings by another key than the settings file does. */
    private static String[] about(String key) {
        var v = Policy.settings().get(key);
        String file = v == null ? key : v.getPath().get(v.getPath().size() - 1);
        String[] a = AdminMenu.about(file);
        return a[0].equals(file) ? new String[] {key, a[1], a[2]} : a;
    }

    private static String now(String setting, String value) {
        String was = Policy.current(setting, value);
        return was.equals("-") || was.equals("?") ? "" : onOff(was) + " → ";
    }

    private static String onOff(String v) { return v.equalsIgnoreCase("true") ? "On" : v.equalsIgnoreCase("false") ? "Off" : v; }

    private static String name(String item) {
        ResourceLocation id = ResourceLocation.tryParse(item);
        return id == null ? item : new ItemStack(BuiltInRegistries.ITEM.get(id)).getHoverName().getString();
    }

    private record Line(String icon, String name, String value, String page) {}

    /** A list too long for one page, with a search box on top. */
    private static void list(List<Row> rows, String page, String label, List<PickList.Entry<Line>> all) {
        int at = page.indexOf('?');
        String typed = at < 0 ? "" : page.substring(at + 1);
        rows.add(Row.input(label, typed, "Search", MenuPayload.PAGE + (at < 0 ? page : page.substring(0, at)) + "?{}"));
        var found = PickList.find(all, typed);
        for (Line l : found.shown()) rows.add(Row.link(l.icon, l.name, l.value, GREY, MenuPayload.PAGE + l.page));
        if (found.shown().isEmpty()) rows.add(Row.note("Nothing by that name."));
        if (found.more() > 0) rows.add(Row.note("And " + found.more() + " more."));
    }

    private static List<Row> settings(String page) {
        List<Row> rows = new ArrayList<>(List.of(Row.back("Rule Changes", BASE), Row.section("Approve a Rule Change")));
        rows.add(Row.link("minecraft:wheat", "One Item's Price or Stock", "", GREY, MenuPayload.PAGE + GOODS));
        List<PickList.Entry<Line>> all = new ArrayList<>();
        Policy.settings().forEach((key, v) -> {
            String now = String.valueOf(v.get()), bad = Policy.validate(key, now);
            if (bad != null) return; // no warrant can change it
            String[] a = about(key);
            all.add(new PickList.Entry<>(new Line(a[1], a[0], v.get() instanceof Boolean b ? b ? "On" : "Off" : now, SET + key), a[0], !a[0].equals(key)));
        });
        list(rows, PlayerPicker.owns(page, NEW) ? page : NEW, "Setting", all);
        return rows;
    }

    private static List<Row> goods(String page) {
        List<Row> rows = new ArrayList<>(List.of(Row.back("Settings", NEW), Row.section("Which Item")));
        List<PickList.Entry<Line>> all = new ArrayList<>();
        for (String m : new String[] {MarketList.GOV, MarketList.FARM})
            for (var e : MarketList.of(m)) if (Warehouse.traded(e.id())) { String n = e.isGroup() ? e.group() : name(e.id()); all.add(new PickList.Entry<>(new Line(e.id(), n, "", GOOD + e.id()), n, false)); }
        list(rows, page, "Item", all);
        return rows;
    }

    private static List<Row> setting(String key) {
        var v = Policy.settings().get(key);
        if (v == null || Policy.validate(key, String.valueOf(v.get())) != null) return settings(NEW);
        String[] a = about(key);
        List<Row> rows = new ArrayList<>(List.of(Row.back("Settings", NEW), Row.section(a[0])));
        if (!a[2].isEmpty()) rows.add(Row.note(a[2]));
        if (v.get() instanceof Boolean b) {
            rows.add(Row.row(a[1], "Now", b ? "On" : "Off", WHITE));
            rows.add(Row.button(b ? "Turn Off" : "Turn On", MenuPayload.PAGE + TO + key + " " + !b));
        } else {
            rows.add(Row.row(a[1], "Now", String.valueOf(v.get()), WHITE));
            rows.add(Row.input("Change It to", "", "Next", MenuPayload.PAGE + TO + key + " {}"));
        }
        return rows;
    }

    private static List<Row> good(String id) {
        if (!Warehouse.traded(id)) return goods(GOODS);
        String pool = Warehouse.pool(id);
        String gName = Warehouse.groupName(pool);
        List<Row> rows = new ArrayList<>(List.of(Row.back("Items", GOODS), Row.section(gName != null ? gName : name(pool))));
        String to = MenuPayload.PAGE + TO;
        rows.add(Row.section("Normal Price"));
        rows.add(Row.row(pool, "Now", ItemTargets.text(Warehouse.targetPrice(pool)), WHITE));
        rows.add(Row.input("Change It to", "", "Next", to + Policy.TARGET_PRICE + " " + pool + " {}"));
        rows.add(Row.button("Work It Out Automatically", to + Policy.TARGET_PRICE + " " + pool + " auto"));
        rows.add(Row.section("Normal Stock"));
        rows.add(Row.row("minecraft:chest", "Now", ItemTargets.text(Math.rint(Warehouse.target(pool))), WHITE));
        rows.add(Row.input("Change It to", "", "Next", to + Policy.TARGET_SUPPLY + " " + pool + " {}"));
        rows.add(Row.button("Work It Out Automatically", to + Policy.TARGET_SUPPLY + " " + pool + " auto"));
        rows.add(Row.section("The Market"));
        boolean buys = Warehouse.bought(pool);
        rows.add(Row.button(buys ? "Stop Buying It" : "Start Buying It Again", to + (buys ? Policy.STOP : Policy.RESUME) + " " + pool));
        return rows;
    }

    /** Who makes the change: the Treasurer first, then everyone else. */
    private static List<Row> who(ServerPlayer p, String page) {
        int q = page.indexOf('?');
        String[] kv = (q < 0 ? page : page.substring(0, q)).substring(TO.length()).split(" ", 2);
        if (kv.length < 2) return settings(NEW);
        String key = kv[0], value = kv[1].trim(), bad = Policy.validate(key, value);
        boolean item = Policy.ACTIONS.contains(key);
        List<Row> rows = new ArrayList<>(List.of(Row.back("Change", item ? GOOD + value.split("\\s+")[0] : SET + key), Row.section("Who Makes the Change")));
        if (bad != null) { rows.add(Row.note(bad)); return rows; }
        String[] t = text(key, value);
        rows.add(Row.row(t[2], t[0], now(key, value) + t[1], WHITE));
        rows.add(Row.section("Players"));
        java.util.function.Function<PlayerPicker.Known, String> ask = k -> Row.confirm("Approve This Change?", t[0] + ": " + now(key, value) + t[1] + ". " + k.name() + " can make it once, and everyone is told.", "Approve", "handle issue " + k.id() + " " + key + " " + value);
        for (var id : Government.holders(p.server, Role.TREASURER)) {
            var k = PlayerPicker.get(p.server, id.toString());
            if (k != null && !id.equals(p.getUUID())) rows.add(Row.link("minecraft:player_head", k.name(), Role.TREASURER.pretty, GREEN, ask.apply(k)));
        }
        rows.addAll(PlayerPicker.rows(p, page, true, k -> {
            Role role = Government.roleOf(p.server, k.id());
            return role == Role.TREASURER ? null : new PlayerPicker.Choice(role == null ? "" : role.pretty, GREY, ask.apply(k));
        }));
        return rows;
    }

    private RulesMenu() {}
}

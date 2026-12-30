package dev.neoplex.core.net;

import dev.neoplex.core.building.Buildings;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** The Government tab: who holds office, the government's buildings, and a page for each building. */
final class GovMenu {
    static List<Row> rows(ServerPlayer p, String page) {
        if (page.equals("new")) return newBuilding(p);
        if (page.startsWith("b:") && page.endsWith("/manager")) return manager(p, page.substring(2, page.length() - 8));
        if (page.startsWith("b:")) return building(p, page.substring(2));
        var server = p.getServer();
        PPData d = PPData.get(server);
        List<Row> g = new ArrayList<>();
        Role mine = Government.roleOf(server, p.getUUID());
        g.add(Row.heading("Government", mine != null ? "You: " + mine.pretty : "", CORAL));
        boolean setsUp = false;
        for (String k : Buildings.KINDS) setsUp |= Government.can(server, p.getUUID(), Buildings.perm(k));
        if (setsUp) g.add(Row.action("New Building", MenuPayload.PAGE + "new"));

        g.add(Row.section("Buildings"));
        List<String> ids = Buildings.ids(server);
        if (ids.isEmpty()) g.add(Row.note(setsUp ? "No buildings yet. Stand on government land and press New Building." : "No buildings yet."));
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

        g.add(Row.section("Officials"));
        for (Role role : Role.values()) {
            var holders = Government.holders(server, role);
            g.add(Row.row(roleIcon(role), role.pretty, holders.isEmpty() ? "Vacant" : String.join(", ", holders.stream().map(u -> d.player(u).lastName).toList()), holders.isEmpty() ? GREY : WHITE));
        }
        if (!d.employees.isEmpty())
            g.add(Row.row("minecraft:leather_chestplate", "Employees", String.join(", ", d.employees.keySet().stream().map(u -> d.player(u).lastName).toList()), WHITE));

        g.add(Row.section("Donate"));
        g.add(Row.input("Plex to Give", "", "Donate", Row.confirm("Donate {} Plex?", "It goes into the treasury and can't be taken back.", "Donate", "gov donate {}")));
        return g;
    }

    static String icon(String kind) {
        return switch (kind) { case "farm" -> "minecraft:hay_block"; case "bank" -> "minecraft:gold_block"; case "warehouse" -> "minecraft:barrel"; case "dock" -> "minecraft:oak_boat"; default -> "minecraft:lectern"; };
    }

    static List<Row> building(ServerPlayer p, String id) {
        var server = p.getServer();
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Government", ""));
        CompoundTag b = Buildings.get(server, id);
        if (b == null) { rows.add(Row.note("This building doesn't exist any more.")); return rows; }
        String name = Buildings.name(b), kind = Buildings.kind(b);
        boolean runs = Buildings.canRun(server, p.getUUID(), id);
        boolean official = Government.can(server, p.getUUID(), Buildings.perm(kind));
        boolean sees = runs || Government.can(server, p.getUUID(), Role.Perm.COURT);
        rows.add(Row.heading(name, name.equals(Buildings.pretty(kind)) ? "" : Buildings.pretty(kind), GREY));
        if (runs) {
            // Mark storage like Create's glue: pick the job, then click two corners in the world
            rows.add(Row.section("Mark Storage"));
            boolean bankPower = Government.can(server, p.getUUID(), Buildings.perm("bank"));
            for (String job : dev.neoplex.core.building.StorageMarker.jobs(kind)) {
                if (job.equals("vault") && !bankPower) continue;
                rows.add(Row.button("Mark " + dev.neoplex.core.building.StorageMarker.label(job), "gov building " + id + " mark " + job));
            }
            rows.add(Row.note("Pick a job, close the menu, then click two opposite corners. Every chest, barrel and vault in between gets that job. Click one chest twice to mark just it. Chests outside a marked area do nothing."));
            var areas = dev.neoplex.core.building.StorageMarker.areas(server, id);
            if (!areas.isEmpty()) {
                rows.add(Row.button("Show Areas", "gov building " + id + " areas"));
                for (int i = 0; i < areas.size(); i++) {
                    String[] a = areas.get(i);
                    String job = dev.neoplex.core.building.StorageMarker.label(a[0]);
                    rows.add(Row.row("minecraft:slime_ball", job + " · " + a[2] + (a[2].equals("1") ? " Container" : " Containers"), a[1], WHITE));
                    if (!a[0].equals("vault") || bankPower)
                        rows.add(Row.button("Remove " + job + " Area " + (i + 1), Row.confirm("Remove This " + job + " Area?", "Its containers unlink. Nothing inside is touched.", "Remove", "gov building " + id + " unmark " + (i + 1))));
                }
            }
        }

        List<String> alerts = Buildings.alerts(server, id);
        if (!alerts.isEmpty() && sees) {
            rows.add(Row.section("Alerts"));
            for (String a : alerts) rows.add(Row.row("minecraft:bell", a, "", RED));
        }

        rows.add(Row.section("Checklist"));
        boolean ready = true;
        for (Object[] c : Buildings.checklist(server, id)) {
            boolean ok = (Boolean) c[1];
            ready &= ok;
            rows.add(Row.row(ok ? "minecraft:lime_dye" : "minecraft:gray_dye", (String) c[0], (String) c[2], ok ? GREEN : GREY));
        }
        rows.add(Row.note(ready ? "Open for business." : "Finish the list to open it."));
        boolean hasBook = kind.equals("market") || kind.equals("farm") || kind.equals("bank");
        if (runs && hasBook) rows.add(Row.button("Make the Counter Book", Row.confirm("Make the Counter Book?", "Hold a Book and Quill in your main hand. It becomes " + name + "'s book, and any older book for it stops working.", "Make It", "gov building " + id + " book")));

        if (sees) {
            var low = Buildings.lowStock(server, kind, 5);
            if (!low.isEmpty()) {
                rows.add(Row.section("Low Stock"));
                for (Object[] l : low) {
                    String item = (String) l[0];
                    var it = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(item));
                    long stock = (Long) l[1], normal = (Long) l[2];
                    rows.add(Row.row(item, it.getDescription().getString(), stock + " of a normal " + String.format(java.util.Locale.ROOT, "%,d", normal), stock == 0 ? RED : CORAL));
                }
            }
            var storage = Buildings.storage(server, id);
            rows.add(Row.section("Storage"));
            if (storage.isEmpty()) rows.add(Row.note("Nothing linked yet."));
            for (String[] s : storage) {
                var pos = dev.neoplex.core.market.Warehouse.pos(s[1]);
                rows.add(Row.row("minecraft:chest", s[0], pos.getX() + ", " + pos.getY() + ", " + pos.getZ(), WHITE));
            }
        }

        rows.add(Row.section("Manager"));
        UUID m = Buildings.manager(b);
        String mName = m == null ? "None" : PPData.get(server).player(m).lastName;
        if (official) rows.add(Row.link("minecraft:player_head", "Manager", mName, m == null ? GREY : WHITE, MenuPayload.PAGE + "b:" + id + "/manager"));
        else rows.add(Row.row("minecraft:player_head", "Manager", mName, m == null ? GREY : WHITE));
        rows.add(Row.note("Managers link storage and see stock, alerts and the log here. They can't take money or goods."));

        if (runs) rows.add(Row.input("Rename", name, "gov building " + id + " name {}"));

        if (sees) {
            rows.add(Row.section("Activity"));
            var log = Buildings.logLines(b);
            if (log.isEmpty()) rows.add(Row.note("Nothing yet."));
            for (int i = 0; i < Math.min(10, log.size()); i++)
                rows.add(Row.row("minecraft:clock", log.get(i)[1], ago(Long.parseLong(log.get(i)[0])), GREY));
        }
        if (official) rows.add(Row.button("Remove Building", Row.confirm("Remove " + name + "?", "Its book stops working and its storage unlinks. Nothing inside is touched, and the land stays the government's.", "Remove It", "gov building " + id + " remove")));
        return rows;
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
        b.add(Row.note(picked > 0 ? "The " + picked + (picked == 1 ? " chunk" : " chunks") + " you picked on the Land map become the building. Then mark its storage from its page here."
                : "The government chunk you're standing on becomes the building. To use more chunks, pick them on the Land map first. Then mark its storage from its page here."));
        String[][] kinds = {
                {"market", "Buys and sells raw materials"},
                {"farm", "Crops, food and drinks"},
                {"bank", "Deposits, withdrawals and receipts"},
                {"warehouse", "Vaults that hold market stock"},
                {"dock", "Where shipments leave for the Mainland"}};
        for (String[] k : kinds) {
            if (!Government.can(server, p.getUUID(), Buildings.perm(k[0]))) continue;
            String pretty = Buildings.pretty(k[0]);
            b.add(Row.link(icon(k[0]), pretty, k[1], GREY, Row.confirm("Make This Plot a " + pretty + "?",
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

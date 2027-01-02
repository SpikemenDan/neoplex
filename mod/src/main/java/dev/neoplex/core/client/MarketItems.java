package dev.neoplex.core.client;

import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.LecternPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The All Items tab of a market's lectern: everything both markets trade on the left, the picked item's week on the right. */
final class MarketItems {
    private static final int ROW = 17;
    private static CompoundTag list; // kept while the game runs, and asked for again each time a counter opens
    private final LecternScreen s;
    private String market, picked = "";
    private CompoundTag item;
    private EditBox search;
    private int scroll, maxScroll;
    private boolean asked;

    private record Line(String heading, String id, String group, List<String> members, float price, int count) {} // a type (and how many it holds) or an item/group (and how many trade at once)
    private List<Line> lines = List.of();
    private String made = "";
    private final java.util.Set<String> open = new java.util.HashSet<>(); // the drop-downs that are open; a search opens every one with a match

    MarketItems(LecternScreen s, String market) { this.s = s; this.market = market; }

    void init() {
        String old = search == null ? "" : search.getValue();
        search = new EditBox(s.font(), 0, 0, 100, 12, Component.literal("Search"));
        search.setBordered(false);
        search.setTextShadow(false);
        search.setTextColor(NeoplexScreen.INK);
        search.setMaxLength(40);
        search.setValue(old);
    }

    boolean typing() { return search != null && search.isFocused(); }
    boolean key(int key, int scan, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE || key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER) search.setFocused(false);
        else search.keyPressed(key, scan, mods);
        return true;
    }
    boolean type(char c, int mods) { return search.charTyped(c, mods); }
    void unfocus() { if (search != null) search.setFocused(false); }
    void scroll(double dy) { scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(dy * ROW * 2))); }

    void tick() {
        for (CompoundTag t; (t = ClientStatus.marketInfo.poll()) != null; ) {
            if (t.contains("types")) { list = t; made = ""; }
            else if (t.getString("item").equals(picked)) item = t;
        }
        if (!asked) { asked = true; ask("list"); }
        else if (!picked.isEmpty() && item == null && ++waited % 10 == 0) ask("i:" + picked);
    }
    private int waited;

    private static void ask(String what) { PacketDistributor.sendToServer(new LecternPayload.Ask(what)); }

    private void pick(String id) { picked = id; item = null; waited = 0; ask("i:" + id); }

    private String shown = "";

    /** The lines to show: a market's items under their types, or only what matches the search. */
    private void make() {
        String q = search.getValue().toLowerCase(Locale.ROOT).trim(), key = market + "|" + q;
        if (list == null || key.equals(made)) return;
        made = key;
        lines = lines(market, q);
        String other = market.equals("gov") ? "farm" : "gov";
        if (lines.isEmpty() && !q.isEmpty() && !lines(other, q).isEmpty()) { market = other; made = market + "|" + q; lines = lines(market, q); } // it's sold at the other one
        if (!key.equals(shown)) scroll = 0; // opening a drop-down keeps the list where it is
        shown = made;
        if (!q.isEmpty() || picked.isEmpty()) { // the first match, or the first thing there is
            String first = null;
            for (Line l : lines) if (l.id != null) { if (l.id.equals(picked)) return; if (first == null) first = l.id; }
            if (first == null && picked.isEmpty()) { ListTag all = list.getList(market, Tag.TAG_COMPOUND); if (!all.isEmpty()) first = all.getCompound(0).getString("id"); }
            if (first != null) pick(first);
        }
    }

    private List<Line> lines(String m, String q) {
        ListTag types = list.getList("types", Tag.TAG_STRING), items = list.getList(m, Tag.TAG_COMPOUND);
        List<Line> out = new ArrayList<>();
        int last = -1, head = 0, count = 0;
        for (int i = 0; i < items.size(); i++) {
            CompoundTag t = items.getCompound(i);
            String id = t.getString("id");
            String grp = t.contains("g") ? t.getString("g") : null;
            List<String> members = readMembers(t, id);
            if (!q.isEmpty() && !matches(q, grp, members)) continue;
            if (t.getByte("t") != last) { last = t.getByte("t"); head = out.size(); count = 0; out.add(null); }
            out.set(head, new Line(types.getString(last), null, null, List.of(), 0, ++count));
            if (!q.isEmpty() || open.contains(types.getString(last))) out.add(new Line(null, id, grp, members, t.getFloat("p"), Math.max(1, t.getByte("n"))));
        }
        return out;
    }

    private static List<String> readMembers(CompoundTag t, String fallback) {
        if (!t.contains("m", Tag.TAG_LIST)) return List.of(fallback);
        ListTag ml = t.getList("m", Tag.TAG_STRING);
        if (ml.isEmpty()) return List.of(fallback);
        List<String> out = new ArrayList<>(ml.size());
        for (int i = 0; i < ml.size(); i++) out.add(ml.getString(i));
        return out;
    }

    private boolean matches(String q, String grp, List<String> members) {
        if (grp != null && grp.toLowerCase(Locale.ROOT).contains(q)) return true;
        for (String mid : members) if (s.item(mid).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) return true;
        return false;
    }

    /** Left page: which market, the search box, and the list. */
    void left(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        make();
        int half = (w - 4) / 2;
        s.pill(g, x, y - 2, half, "Government", market.equals("gov"), true, mx, my, () -> { market = "gov"; unfocus(); });
        s.pill(g, x + half + 4, y - 2, half, "Farmer's", market.equals("farm"), true, mx, my, () -> { market = "farm"; unfocus(); });
        int sy = y + 19;
        NeoplexScreen.rounded(g, x, sy, w, 16, search.isFocused() ? NeoplexScreen.CORAL : NeoplexScreen.TAN_DARK);
        NeoplexScreen.rounded(g, x + 1, sy + 1, w - 2, 14, 0xFFFFFFFF);
        lens(g, x + 5, sy + 4);
        search.setX(x + 17); search.setY(sy + 4); search.setWidth(w - 22);
        if (search.getValue().isEmpty() && !search.isFocused()) s.text(g, "Search", x + 17, sy + 4, NeoplexScreen.DIM);
        else search.render(g, mx, my, 0);
        s.hit(x, sy, w, 16, () -> search.setFocused(true));

        int top = sy + 20, foot = y + h, area = foot - top, total = 0;
        for (Line l : lines) total += ROW;
        maxScroll = Math.max(0, total - area);
        scroll = Math.min(scroll, maxScroll);
        g.enableScissor(x - 4, top, x + w + 4, foot);
        int ly = top - scroll;
        for (Line l : lines) {
            if (ly + ROW > top && ly < foot) {
                boolean hover = my >= top && my < foot && LecternScreen.in(mx, my, x, ly, w - 6, ROW);
                int y0 = Math.max(ly, top), hh = Math.min(ly + ROW, foot) - y0;
                if (l.id == null) {
                    boolean down = !search.getValue().isBlank() || open.contains(l.heading);
                    NeoplexScreen.rounded(g, x - 3, ly + 1, w - 2, ROW - 2, hover ? 0xFFEBDDC8 : 0xFFF1E7D8);
                    arrow(g, x + 3, ly + 5, down, NeoplexScreen.CORAL_TEXT);
                    s.text(g, l.heading, x + 14, ly + 5, NeoplexScreen.CORAL_TEXT);
                    String n = String.valueOf(l.count);
                    s.text(g, n, x + w - 10 - s.font().width(n), ly + 5, NeoplexScreen.DIM);
                    s.hit(x - 3, y0, w - 3, hh, () -> { unfocus(); if (!search.getValue().isBlank()) return; if (!open.remove(l.heading)) open.add(l.heading); made = ""; });
                } else {
                    boolean on = l.id.equals(picked);
                    if (on || hover) NeoplexScreen.rounded(g, x - 3, ly, w - 2, ROW, on ? 0xFFFFD9C9 : 0xFFFBEDE2);
                    int idx = dev.neoplex.core.rules.MarketGroups.cycleIndex(net.minecraft.Util.getMillis(), l.members.size());
                    ItemStack st = s.item(l.members.get(idx));
                    String label = l.group != null ? l.group : st.getHoverName().getString();
                    s.bundle(g, st, l.count, x, ly);
                    String p = money(l.price * l.count, l.count);
                    s.text(g, p, x + w - 10 - s.font().width(p), ly + 4, NeoplexScreen.INK);
                    s.text(g, s.cut(label, w - 38 - s.font().width(p)), x + 21, ly + 4, on ? NeoplexScreen.CORAL_TEXT : NeoplexScreen.INK);
                    if (hover && l.members.size() > 1) s.tip(label, "Variant (" + (idx + 1) + "/" + l.members.size() + "): " + st.getHoverName().getString());
                    s.hit(x - 3, y0, w - 3, hh, () -> { unfocus(); if (!l.id.equals(picked)) pick(l.id); });
                }
            }
            ly += ROW;
        }
        g.disableScissor();
        s.bar(g, x + w + 1, top, area, total, scroll, maxScroll);
    }

    /** Right page: the picked item, its price now, and price, supply and demand over the last 7 days. */
    void right(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        if (picked.isEmpty()) return;
        List<String> members = item != null ? readMembers(item, picked) : List.of(picked);
        int idx = dev.neoplex.core.rules.MarketGroups.cycleIndex(net.minecraft.Util.getMillis(), members.size());
        ItemStack st = s.item(members.get(idx));
        String title = item != null && item.contains("g") ? item.getString("g") : st.getHoverName().getString();
        int n = item == null ? 1 : Math.max(1, item.getInt("bundle"));
        s.bundle(g, st, n, x, y - 3);
        s.text(g, s.cut(title, w - (item != null && item.contains("about") ? 36 : 22)), x + 21, y + 1, NeoplexScreen.INK);
        if (members.size() > 1 && LecternScreen.in(mx, my, x, y - 3, w - 16, 18)) {
            List<String> lines = new ArrayList<>();
            lines.add(title + " (" + members.size() + " variants)");
            lines.add("Showing: " + st.getHoverName().getString());
            lines.add("Pick any in-stock variant when buying.");
            s.tip(lines.toArray(String[]::new));
        }
        if (item == null) return;
        String each = n > 1 ? n + " for " : "", price = dev.neoplex.core.rules.PlexSign.in(each + money(item.getFloat("price") * n, n) + " Plex");
        int gy = y + 20;
        if (item.getBoolean("imported")) { label(g, x, gy, w, "Price", price); label(g, x, gy + 14, w, "Supply", "Never Runs Out"); return; }
        int[] vintages = item.getIntArray("vintages");
        if (vintages.length > 0) { // what each Vintage sells for; the plots under it get a little lower
            if (NeoplexScreen.what(g, x + w - 12, y - 1, mx, my)) s.tip(item.getString("about").split("\n"));
            NeoplexScreen.smallText(g, "Vintage", x, gy + 1, NeoplexScreen.GREY);
            NeoplexScreen.smallText(g, "Pays", x, gy + 10, NeoplexScreen.GREY);
            NeoplexScreen.vintages(g, vintages, item.getLongArray("pays"), x + 31, gy - 3, w - 31);
            gy += 25;
        }
        int ph = (y + h - gy - 10) / 3 - 14; // three plots, each under its own line of text
        plot(g, x, gy, w, ph, "Price", price, item.getList("prices", Tag.TAG_FLOAT), NeoplexScreen.CORAL, v -> dev.neoplex.core.rules.PlexSign.in(each + money(v * n, n) + " Plex"), mx, my);
        gy += ph + 14;
        plot(g, x, gy, w, ph, "Supply", LecternScreen.stock(item.getLong("stock"), st), item.getList("supply", Tag.TAG_FLOAT), 0xFF4FA56C, v -> LecternScreen.stock((long) v, st) + " in Stock", mx, my);
        gy += ph + 14;
        bars(g, x, gy, w, ph, item.getList("demand", Tag.TAG_FLOAT), mx, my);
        gy += ph + 13;
        s.text(g, "7 Days Ago", x, gy, NeoplexScreen.DIM);
        s.text(g, "Now", x + w - s.font().width("Now"), gy, NeoplexScreen.DIM);
    }

    private void label(GuiGraphics g, int x, int y, int w, String a, String b) {
        s.text(g, a, x, y, NeoplexScreen.GREY);
        s.text(g, b, x + w - s.font().width(b), y, NeoplexScreen.INK);
    }

    private static void ground(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFFF3EADB);
        g.fill(x, y + h, x + w, y + h + 1, NeoplexScreen.TAN);
    }

    private void plot(GuiGraphics g, int x, int y, int w, int h, String name, String value, ListTag points, int color, java.util.function.DoubleFunction<String> says, int mx, int my) {
        label(g, x, y, w, name, value);
        y += 11;
        ground(g, x, y, w, h);
        int n = points.size();
        if (n < 2) return;
        float lo = Float.MAX_VALUE, hi = 0;
        for (int i = 0; i < n; i++) if (points.getFloat(i) >= 0) { lo = Math.min(lo, points.getFloat(i)); hi = Math.max(hi, points.getFloat(i)); }
        if (hi - lo < hi * 0.05f + 1e-4f) { lo -= hi * 0.05f + 0.01f; hi += hi * 0.05f + 0.01f; } // hardly moved: a level line in the middle
        int px = -1, py = 0;
        for (int i = 0; i < n; i++) {
            float v = points.getFloat(i);
            if (v < 0) continue;
            int vx = x + i * (w - 1) / (n - 1), vy = y + h - 4 - Math.round((v - lo) / (hi - lo) * (h - 6));
            if (px >= 0) {
                for (int cx = px; cx < vx; cx++) { int cy = py + (vy - py) * (cx - px) / Math.max(1, vx - px); g.fill(cx, cy + 2, cx + 1, y + h, color & 0xFFFFFF | 0x30000000); }
                NeoplexScreen.line(g, px, py, vx, vy, color);
            }
            px = vx; py = vy;
        }
        if (LecternScreen.in(mx, my, x, y, w, h)) {
            int i = Math.round((mx - x) * (n - 1) / (float) (w - 1));
            float v = points.getFloat(i);
            if (v >= 0) { g.fill(mx, y, mx + 1, y + h, NeoplexScreen.GREY); s.tip(says.apply(v), ago((n - 1 - i) * 168 / n)); }
        }
    }

    private void bars(GuiGraphics g, int x, int y, int w, int h, ListTag b, int mx, int my) {
        label(g, x, y, w, "Demand", LecternScreen.num(item.getLong("bought")) + " Bought");
        y += 11;
        ground(g, x, y, w, h);
        int n = b.size();
        float hi = 1;
        for (int i = 0; i < n; i++) hi = Math.max(hi, b.getFloat(i));
        for (int i = 0; i < n; i++) {
            int x0 = x + i * w / n, x1 = x + (i + 1) * w / n - 1;
            float v = b.getFloat(i);
            boolean hover = LecternScreen.in(mx, my, x0, y, x1 - x0 + 1, h);
            if (v > 0) g.fill(x0, y + h - Math.max(1, Math.round(v / hi * (h - 3))), x1, y + h, hover ? 0xFF3F6FA8 : 0xFF6C96C8);
            if (hover) s.tip(LecternScreen.num((long) v) + " Bought", ago((n - 1 - i) * 168 / n));
        }
    }

    /** The price of one with its decimals, or a bundle's total, which is whole like all money. */
    private static String money(double v, int n) { return LecternScreen.unit(dev.neoplex.core.rules.StockMath.shown(v / n, n)); }

    private static String ago(int hours) { return hours < 1 ? "Now" : hours < 24 ? hours + (hours == 1 ? " Hour Ago" : " Hours Ago") : hours / 24 + (hours / 24 == 1 ? " Day Ago" : " Days Ago"); }

    /** A drop-down's arrow: down when it's open, right when it's closed. */
    private static void arrow(GuiGraphics g, int x, int y, boolean down, int c) {
        for (int i = 0; i < 4; i++) if (down) g.fill(x + i, y + 1 + i, x + 7 - i, y + 2 + i, c); else g.fill(x + 1 + i, y + i, x + 2 + i, y + 7 - i, c);
    }

    /** A little magnifying glass. */
    private static void lens(GuiGraphics g, int x, int y) {
        int c = NeoplexScreen.GREY;
        g.fill(x + 1, y, x + 5, y + 1, c); g.fill(x + 1, y + 5, x + 5, y + 6, c); g.fill(x, y + 1, x + 1, y + 5, c); g.fill(x + 5, y + 1, x + 6, y + 5, c);
        g.fill(x + 5, y + 5, x + 6, y + 6, c); g.fill(x + 6, y + 6, x + 7, y + 7, c); g.fill(x + 7, y + 7, x + 8, y + 8, c);
    }
}

package dev.neoplex.core.client;

import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.MenuPayload;
import dev.neoplex.core.net.MenuRequestPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Neoplex menu: tabs drawn over the dimmed game, in Minecraft's font, with real item icons. The server
 * decides what's in it (see MenuData), so the contents can change without a client update.
 */
public final class NeoplexScreen extends Screen {
    static final int CORAL = 0xFFFF8559, WHITE = 0xFFFFFFFF, GREY = 0xFF807A72, DIM = 0xFFAAA399, LINE = 0xFFE4DDD2, INK = 0xFF1A1A1A,
            PAPER = 0xFFF7F3EC, CORAL_TEXT = 0xFFB03C14;
    static int lastTab;

    private int tab;
    private String page = "";
    private net.minecraft.client.gui.components.EditBox input;
    private String inputCommand = "";
    /** A question waiting for Confirm or Cancel: title, body, button label, command. Null when none. */
    private String[] asking;
    private int seenVersion = -1;
    private MenuPayload data;
    private double scroll;
    private float underlineX = -1, underlineW;
    private int refreshIn = -1;
    private final Map<String, ItemStack> icons = new HashMap<>();

    /** Clickable areas, rebuilt each frame. */
    private record Hit(int x0, int y0, int x1, int y1, Runnable action) {}
    private final List<Hit> hits = new ArrayList<>();

    public NeoplexScreen() {
        super(Component.literal("Neoplex"));
        this.tab = lastTab;
    }

    static void open() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        mc.setScreen(new NeoplexScreen());
        LandMap.onOpen();
        request(lastTab, lastTab == 1 ? LandMap.page() : ""); // the Land tab keeps what was picked on its map
    }

    static void request(int tab, String page) {
        ClientNet.requestMenu(tab, page);
    }

    @Override
    protected void init() {
        input = new net.minecraft.client.gui.components.EditBox(font, 0, 0, 150, 16, Component.literal("Text"));
        input.setBordered(false); // drawn as a white field with an ink outline instead
        input.setTextColor(INK);
        input.setMaxLength(160);
        input.visible = false;
        addWidget(input);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (ClientStatus.menuVersion != seenVersion && ClientStatus.menu != null) {
            seenVersion = ClientStatus.menuVersion;
            data = ClientStatus.menu;
            if (data.tabs().isEmpty()) tab = 0; else tab = Math.min(tab, data.tabs().size() - 1);
            page = data.page();
            if (input != null && !input.isFocused())
                for (MenuPayload.Row r : data.tabs().isEmpty() ? List.<MenuPayload.Row>of() : data.tabs().get(tab).rows())
                    if (r.kind() == MenuPayload.INPUT) input.setValue(r.value());
        }
        if (refreshIn > 0 && --refreshIn == 0) request(tab, page);
        if (onLand() && LandMap.due()) { page = LandMap.page(); request(tab, page); }
        if (ClientStatus.current == null) onClose(); // left the server, or the rules went off
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (asking != null) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { asking = null; return true; }
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) { String c = asking[3]; asking = null; send(c); return true; }
            return true;
        }
        if (input != null && input.isFocused()) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) { submitInput(); return true; }
            if (key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return input.keyPressed(key, scan, mods);
            input.setFocused(false);
            return true;
        }
        if (StatusDisplay.MENU.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    private boolean onLand() {
        return data != null && tab < data.tabs().size() && data.tabs().get(tab).title().equals("Land");
    }

    @Override
    public void onClose() {
        TerrainMap.save();
        lastTab = tab;
        super.onClose();
    }

    ItemStack icon(String id) {
        if (id == null || id.isEmpty()) return ItemStack.EMPTY;
        return icons.computeIfAbsent(id, k -> {
            ResourceLocation rl = ResourceLocation.tryParse(k);
            var item = rl == null ? null : BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
            if (item == null) item = Items.PAPER;
            return item == null ? ItemStack.EMPTY : new ItemStack(item);
        });
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.fill(0, 0, width, height, 0x60101014); // darker than the blur alone, so the text reads over bright sky
        hits.clear();
        tip = null; tipColor = 0;
        boolean inputShown = false;
        int w = Math.min(onLand() ? 640 : 440, width - 40), left = (width - w) / 2, top = height < 420 ? 48 : height / 2 - 100; // short windows use the full height
        // the page fits what's on it (the Land tab always takes the full height, its map sizes itself to the space)
        int fullBottom = height - 10;
        int panelBottom = onLand() || lastContentH <= 0 ? fullBottom : Math.min(fullBottom, top + 18 + lastContentH + 28);
        panel(g, left - 14, top - 22, w + 28, panelBottom - (top - 22));

        if (data == null || data.tabs().isEmpty()) {
            g.drawCenteredString(font, "Loading…", width / 2, height / 2, WHITE);
            return;
        }

        // The open tab's name as a big title inside the page; the tabs are folder tabs standing on the frame's top edge, right side.
        title(g, left, top - 13, data.tabs().get(tab).title());
        int edge = top - 22 - 3; // outer edge of the coral frame
        int tx = left + w + 6;
        for (int i = data.tabs().size() - 1; i >= 0; i--) {
            String t = data.tabs().get(i).title();
            int tw = font.width(t) + 16, th = i == tab ? 19 : 16;
            tx -= tw;
            boolean on = i == tab;
            boolean hover = !on && mx >= tx && mx <= tx + tw && my >= edge - th && my <= edge;
            int y0 = edge - th;
            g.fill(tx + 1, y0 - 1, tx + tw - 1, edge + (on ? 4 : 0), INK);   // outline with cut top corners
            g.fill(tx, y0, tx + tw, edge + (on ? 4 : 0), INK);
            if (on) {
                g.fill(tx + 1, y0, tx + tw - 1, y0 + 3, CORAL);               // the open folder: coral lip, paper body joined to the page
                g.fill(tx + 1, y0 + 3, tx + tw - 1, edge + 4, PAPER);
            } else {
                g.fill(tx + 1, y0, tx + tw - 1, edge, hover ? HOVER_FACE : 0xFFE9E1D4);
                g.fill(tx + 1, edge - 1, tx + tw - 1, edge, 0xFFD6CCBC);
            }
            g.drawString(font, t, tx + 8, y0 + (on ? 7 : 5), on ? INK : hover ? INK : GREY, false);
            final int idx = i;
            hits.add(new Hit(tx, y0, tx + tw, edge, () -> { if (tab != idx || !page.isEmpty()) { tab = idx; scroll = 0; page = data.tabs().get(idx).title().equals("Land") ? LandMap.page() : ""; request(tab, page); } }));
            tx -= 2;
        }

        // Rows, scrolled inside the area below the tabs.
        boolean showReply = reply != null && net.minecraft.Util.getMillis() - replyAt < 10000;
        int areaTop = top + 18, areaBottom = panelBottom - 32; // room for a reply is always kept, so nothing moves when one arrives
        int y = areaTop - (int) scroll;
        g.enableScissor(left - 4, areaTop - 2, left + w + 4, areaBottom);
        int contentStart = y;
        List<MenuPayload.Row> rows = new ArrayList<>();
        for (MenuPayload.Row r0 : data.tabs().get(tab).rows())
            rows.add(r0.kind() == MenuPayload.NOTE || r0.kind() == MenuPayload.MAP || r0.kind() == MenuPayload.INPUT || r0.kind() == MenuPayload.SWATCH ? r0 : r0.titled());
        for (MenuPayload.Row r : rows) {
            switch (r.kind()) {
                case MenuPayload.HEADING -> {
                    if (onLand() && LandMap.compact(areaTop, areaBottom)) continue;
                    if (r.label().equalsIgnoreCase(data.tabs().get(tab).title())) { // the banner already names the tab: just a quiet line
                        List<MenuPayload.Row> acts = new ArrayList<>();
                        for (int k = rows.indexOf(r) + 1; k < rows.size() && rows.get(k).kind() == MenuPayload.ACTION; k++) acts.add(rows.get(k));
                        if (!r.value().isEmpty()) g.drawString(font, r.value(), left, y + 5, r.color() == 0xFFFFFF || r.color() == 0 ? GREY : value(r.color()), false);
                        int ax = left + w;
                        for (MenuPayload.Row a : acts) {
                            int bw = font.width(a.label()) + 20;
                            ax -= bw;
                            drawButton(g, a.label(), a.command(), ax, y - 1, bw, 18, mx, my, areaTop, areaBottom);
                            ax -= 6;
                        }
                        y += r.value().isEmpty() && acts.isEmpty() ? 0 : 24;
                        continue;
                    }
                    if (tab == 0 && minecraft != null && minecraft.player != null) { // the player's own card: who you are, apart from the numbers below
                        List<MenuPayload.Row> acts = new ArrayList<>();
                        for (int k = rows.indexOf(r) + 1; k < rows.size() && rows.get(k).kind() == MenuPayload.ACTION; k++) acts.add(rows.get(k));
                        int cx0 = left - 3, cx1 = left + w + 3, cy0 = y - 1, cy1 = y + 45; // inside the scroll clip, so the outline shows
                        g.fill(cx0 - 1, cy0, cx1 + 1, cy1, INK);
                        g.fill(cx0, cy0 - 1, cx1, cy1 + 1, INK);
                        g.fill(cx0, cy0, cx1, cy1, WHITE);
                        g.fill(cx0, cy1 - 3, cx1, cy1, LINE);                   // a little depth at the foot
                        g.fill(cx0, cy0, cx0 + 4, cy1, CORAL);                  // coral spine
                        g.fill(cx0, cy1 - 3, cx0 + 4, cy1, CORAL_DARK);
                        int fx = left + 6, fy = y + 3;
                        g.fill(fx - 1, fy - 1, fx + 33, fy + 33, INK);
                        PlayerFaceRenderer.draw(g, minecraft.player.getSkin(), fx, fy, 32);
                        int nx = fx + 42;
                        g.pose().pushPose();
                        g.pose().translate(nx, y + 6, 0);
                        g.pose().scale(1.6f, 1.6f, 1f);
                        g.drawString(font, r.label(), 0, 0, INK, false);
                        g.pose().popPose();
                        if (!r.value().isEmpty()) { // status as a small badge under the name
                            int bc = value(r.color());
                            int bw = font.width(r.value()) + 10;
                            g.fill(nx, y + 23, nx + bw, y + 35, INK);
                            g.fill(nx + 1, y + 24, nx + bw - 1, y + 34, bc == INK ? GREY : bc);
                            g.drawString(font, r.value(), nx + 5, y + 26, WHITE, false);
                        }
                        int ax = left + w;
                        for (MenuPayload.Row a0 : acts) {
                            int bw = font.width(a0.label()) + 20;
                            ax -= bw;
                            drawButton(g, a0.label(), a0.command(), ax - 4, y + 10, bw, 18, mx, my, areaTop, areaBottom);
                            ax -= 6;
                        }
                        y += 60;
                        continue;
                    }
                    int hx = left;
                    { // the player's own header gets a card of its own, so it stands apart from the numbers below
                        List<MenuPayload.Row> acts0 = new ArrayList<>();
                        for (int k = rows.indexOf(r) + 1; k < rows.size() && rows.get(k).kind() == MenuPayload.ACTION; k++) acts0.add(rows.get(k));
                        int end0 = left + (tab == 0 ? 22 : 0) + Math.round(font.width(r.label()) * 1.6f) + (acts0.isEmpty() || r.value().isEmpty() ? 0 : 10 + font.width(r.value()));
                        int need0 = 0;
                        for (MenuPayload.Row a0 : acts0) need0 += font.width(a0.label()) + 26;
                        boolean below0 = !acts0.isEmpty() && left + w - need0 < end0 + 8;
                        int cb = y + (below0 ? 46 : 22);
                        g.fill(left - 7, y - 6, left + w + 7, cb, INK);
                        g.fill(left - 6, y - 5, left + w + 6, cb - 1, WHITE);
                        g.fill(left - 6, y - 5, left - 3, cb - 1, CORAL);
                        g.fill(left - 6, cb - 3, left + w + 6, cb - 1, LINE);
                        y += 2; hx += 2;
                    }
                    if (tab == 0 && minecraft != null && minecraft.player != null) {
                        PlayerFaceRenderer.draw(g, minecraft.player.getSkin(), hx, y, 16);
                        hx += 22;
                    }
                    g.pose().pushPose();
                    g.pose().translate(hx, y + 1, 0);
                    g.pose().scale(1.6f, 1.6f, 1f);
                    g.drawString(font, r.label(), 0, 0, INK, false);
                    g.pose().popPose();
                    List<MenuPayload.Row> actions = new ArrayList<>();
                    for (int k = rows.indexOf(r) + 1; k < rows.size() && rows.get(k).kind() == MenuPayload.ACTION; k++) actions.add(rows.get(k));
                    int nameEnd = hx + Math.round(font.width(r.label()) * 1.6f);
                    if (!r.value().isEmpty()) {
                        if (actions.isEmpty()) g.drawString(font, r.value(), left + w - font.width(r.value()), y + 5, value(r.color()), false);
                        else {
                            g.drawString(font, r.value(), nameEnd + 10, y + 5, value(r.color()), false);
                            nameEnd += 10 + font.width(r.value());
                        }
                    }
                    int need = 0;
                    for (MenuPayload.Row a : actions) need += font.width(a.label()) + 26;
                    boolean below = !actions.isEmpty() && left + w - need < nameEnd + 8; // no room beside the name: put them on a line of their own
                    if (below) y += 24;
                    int ax = left + w;
                    for (MenuPayload.Row a : actions) {
                        int bw = font.width(a.label()) + 20, bh = 18;
                        ax -= bw;
                        drawButton(g, a.label(), a.command(), ax, y - 1, bw, bh, mx, my, areaTop, areaBottom);
                        ax -= 6;
                    }
                    y += 28;
                }
                case MenuPayload.SECTION -> {
                    y += 4;
                    y += 4;
                    g.drawString(font, r.label(), left, y, CORAL_TEXT, false);
                    y += 14;
                }
                case MenuPayload.ROW -> {
                    boolean hover = mx >= left && mx <= left + w && my >= y - 2 && my < y + 18 && my >= areaTop && my < areaBottom;
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    if (!ic.isEmpty()) { slot(g, left - 1, y - 1); g.renderItem(ic, left, y); lx += 24; }
                    g.drawString(font, r.label(), lx, y + 4, GREY, false);
                    String v = r.value();
                    int maxV = w - (lx - left) - font.width(r.label()) - 12;
                    if (font.width(v) > maxV && maxV > 20) v = font.plainSubstrByWidth(v, maxV - 6) + "…";
                    g.drawString(font, v, left + w - font.width(v), y + 4, value(r.color()), false);
                    y += 24;
                }
                case MenuPayload.BUTTON -> {
                    y += 4;
                    int bw = font.width(r.label()) + 20, bh = 18;
                    drawButton(g, r.label(), r.command(), left, y, bw, bh, mx, my, areaTop, areaBottom);
                    y += bh + 6;
                }
                case MenuPayload.NOTE -> {
                    y += 2;
                    for (FormattedCharSequence line : font.split(Component.literal(r.label()), w)) {
                        g.drawString(font, line, left, y, GREY, false);
                        y += 11;
                    }
                    y += 3;
                }
                case MenuPayload.LINK -> {
                    boolean hover = mx >= left && mx <= left + w && my >= y - 2 && my < y + 18 && my >= areaTop && my < areaBottom;
                    if (hover) g.fill(left - 4, y - 2, left + w + 4, y + 18, 0xFFEFE9DF);
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    if (!ic.isEmpty()) { slot(g, left - 1, y - 1); g.renderItem(ic, left, y); lx += 24; }
                    g.drawString(font, r.label(), lx, y + 4, INK, false);
                    String v = r.value();
                    int maxV = w - (lx - left) - font.width(r.label()) - 26;
                    if (font.width(v) > maxV && maxV > 20) v = font.plainSubstrByWidth(v, maxV - 6) + "…";
                    g.drawString(font, "›", left + w - font.width("›"), y + 4, hover ? CORAL_TEXT : DIM, false);
                    g.drawString(font, v, left + w - 10 - font.width(v), y + 4, value(r.color()), false);
                    if (y + 18 > areaTop && y < areaBottom) { String c = r.command(); hits.add(new Hit(left - 4, Math.max(y - 2, areaTop), left + w + 4, Math.min(y + 18, areaBottom), () -> run(c))); }
                    y += 24;
                }
                case MenuPayload.BACK -> {
                    String t = "‹ " + r.label();
                    boolean hover = mx >= left && mx <= left + font.width(t) && my >= y - 2 && my < y + 10;
                    g.drawString(font, t, left, y, hover ? CORAL_TEXT : GREY, false);
                    String c = r.command();
                    hits.add(new Hit(left, y - 2, left + font.width(t), y + 10, () -> run(c)));
                    y += 16;
                }
                case MenuPayload.INPUT -> {
                    y += 2;
                    g.drawString(font, r.label(), left, y + 4, GREY, false);
                    String saveLabel = r.icon().isEmpty() ? "Save" : r.icon(); // an input row's icon field names its button
                    int bw = font.width(saveLabel) + 20;
                    int iw = Math.min(180, w - font.width(r.label()) - bw - 24);
                    int fx = left + w - bw - 8 - iw;
                    input.setX(fx + 4); input.setY(y + 4); input.setWidth(iw - 8);
                    input.visible = y >= areaTop && y + 16 <= areaBottom;
                    inputShown = input.visible;
                    inputCommand = r.command();
                    if (input.visible) {
                        g.fill(fx, y - 1, fx + iw, y + 17, input.isFocused() ? CORAL : INK);
                        g.fill(fx + 1, y, fx + iw - 1, y + 16, WHITE);
                        if (input.isFocused()) input.render(g, mx, my, delta);
                        else g.drawString(font, font.plainSubstrByWidth(input.getValue(), iw - 8), fx + 4, y + 4, INK, false); // flat text, no shadow, until typing
                    }
                    drawButton(g, saveLabel, "\u0000input", left + w - bw, y - 1, bw, 18, mx, my, areaTop, areaBottom);
                    y += 26;
                }
                case MenuPayload.MAP -> {
                    y += LandMap.render(g, font, left, y, w, mx, my, r.value(), r.label(), areaTop, areaBottom);
                }
                case MenuPayload.SWATCH -> {
                    String[] names = r.label().split("\\|"), hex = r.value().split(",");
                    int sx = left;
                    for (int k = 0; k < hex.length && k < names.length; k++) {
                        int col;
                        try { col = 0xFF000000 | Integer.parseInt(hex[k], 16); } catch (NumberFormatException e) { continue; }
                        boolean picked = k == r.color();
                        boolean hover = mx >= sx && mx < sx + 16 && my >= y && my < y + 16 && my >= areaTop && my < areaBottom;
                        if (picked) g.fill(sx - 2, y - 2, sx + 18, y + 18, CORAL);
                        g.fill(sx, y, sx + 16, y + 16, INK);
                        g.fill(sx + 1, y + 1, sx + 15, y + 15, col);
                        g.fill(sx + 1, y + 1, sx + 15, y + 2, 0x40FFFFFF);
                        g.fill(sx + 1, y + 13, sx + 15, y + 15, 0x40000000);
                        if (hover) { g.renderOutline(sx, y, 16, 16, WHITE); tip = List.of(names[k], picked ? "Your Color" : "Click to Use"); }
                        String cmd = r.command().replace("{}", names[k]);
                        if (y + 16 > areaTop && y < areaBottom && !picked) hits.add(new Hit(sx, y, sx + 16, y + 16, () -> run(cmd)));
                        sx += 22;
                    }
                    y += 26;
                }
                default -> {}
            }
        }
        g.disableScissor();
        if (!inputShown && input != null) { input.visible = false; if (input.isFocused()) input.setFocused(false); }
        int contentH = y - contentStart;
        lastContentH = contentH;
        maxScroll = Math.max(0, contentH - (areaBottom - areaTop));
        if (scroll > maxScroll) scroll = maxScroll;

        if (showReply) {
            int ry = panelBottom - 26;
            var lines = font.split(reply, w);
            int bottom = ry + (lines.size() > 1 ? 21 : 11);
            g.fill(left - 5, ry - 4, left + w + 5, bottom + 1, INK);
            g.fill(left - 4, ry - 3, left + w + 4, bottom, WHITE);
            g.fill(left - 4, ry - 3, left - 2, bottom, CORAL);
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), left + 2, ry + i * 10, INK, false);
        }
        if (tip != null && asking == null) tooltip(g, tip, mx, my);
        if (asking != null) drawConfirm(g, mx, my);
    }

    static int claimColor(char c) {
        return switch (c) { case 'm' -> 0xFF8559; case 'g' -> 0x5FA8E8; case 'o' -> 0xE0E0E0; default -> 0x000000; };
    }

    private void drawConfirm(GuiGraphics g, int mx, int my) {
        hits.clear(); // only the dialog's buttons answer while it's open
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, 0, width, height, 0x99000000);
        int bw = Math.min(300, width - 40);
        var body = new ArrayList<>(font.split(Component.literal(asking[1]), bw - 24));
        int maxLines = Math.max(1, (height - 20 - 34 - 44) / 11); // always fits on screen
        while (body.size() > maxLines) body.remove(body.size() - 1);
        int bh = 34 + body.size() * 11 + 14 + 18 + 12;
        int x = (width - bw) / 2, y = (height - bh) / 2;
        panel(g, x, y, bw, bh);
        title(g, x + 12, y + 9, asking[0]);
        int ty = y + 34;
        for (var line : body) { g.drawString(font, line, x + 12, ty, GREY, false); ty += 11; }
        int by = y + bh - 30;
        int okW = font.width(asking[2]) + 24, noW = font.width("Cancel") + 24;
        int okX = x + bw - 12 - okW, noX = okX - 8 - noW;
        boolean okHover = mx >= okX && mx <= okX + okW && my >= by && my <= by + 18;
        boolean noHover = mx >= noX && mx <= noX + noW && my >= by && my <= by + 18;
        mainButton(g, okX, by, okW, 18, okHover, asking[2]);
        plainButton(g, noX, by, noW, 18, noHover, "Cancel");
        g.pose().popPose();
        String cmd = asking[3];
        hits.add(new Hit(okX, by, okX + okW, by + 18, () -> { asking = null; send(cmd); }));
        hits.add(new Hit(noX, by, noX + noW, by + 18, () -> asking = null));
    }

    private void submitInput() {
        String text = input.getValue().trim();
        if (text.isEmpty()) return;
        input.setFocused(false);
        run(inputCommand.replace("{}", text));
    }

    private final Map<String, Long> hoverSince = new HashMap<>();

    /** Plain white buttons, and solid coral for the main action (Buy, Pay and the like). */
    private void drawButton(GuiGraphics g, String label, String cmd, int x, int y, int bw, int bh, int mx, int my, int areaTop, int areaBottom) {
        boolean hover = mx >= x && mx <= x + bw && my >= y && my <= y + bh && my >= areaTop && my < areaBottom;
        boolean main = isMain(label);
        String key = label + "@" + x;
        long now = net.minecraft.Util.getMillis();
        if (hover) hoverSince.putIfAbsent(key, now); else hoverSince.remove(key);
        if (main) mainButton(g, x, y, bw, bh, hover, label);
        else plainButton(g, x, y, bw, bh, hover, label);
        if (y + bh > areaTop && y < areaBottom) hits.add(new Hit(x, Math.max(y, areaTop), x + bw, Math.min(y + bh, areaBottom), () -> run(cmd))); // also when partly scrolled out
    }

    static boolean isMain(String label) {
        for (String p : new String[] {"Buy ", "Pay ", "Donate", "Make ", "Become a Settler", "Hire"}) if (label.startsWith(p)) return true;
        return false;
    }

    static final int LABEL = GREY, CORAL_DARK = 0xFFB9502C, CORAL_LIGHT = 0xFFFFB092;

    /** Values keep their meaning colour, darkened to read on paper, and anything plain is ink. */
    static int value(int rgb) {
        int c = rgb & 0xFFFFFF;
        if (c == 0 || c == 0xB8B8B8 || c == 0xE0E0E0 || c == 0xFFFFFF) return INK;
        int r = c >> 16 & 255, gr = c >> 8 & 255, b = c & 255;
        if (gr > r + 20 && gr > b) return 0xFF2E8B4E;              // green
        if (r > 200 && gr < 120 && b < 120) return 0xFFC8402E;     // red
        if (r > 200 && gr >= 100 && gr < 180) return CORAL_TEXT;   // coral and orange
        if (r == gr && gr == b) return r > 150 ? GREY : INK;      // greys
        return 0xFF000000 | c;
    }

    static final int SLOT_DARK = 0xFF6F6455, SLOT_FACE = 0xFFA89C8A, HOVER_FACE = 0xFFFFE0D3;

    /** The page, built like a Minecraft panel: ink outline with cut corners, a bevelled coral frame, plain paper. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 4, y - 3, x + w + 4, y + h + 3, INK);
        g.fill(x - 3, y - 4, x + w + 3, y + h + 4, INK);
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, CORAL);
        g.fill(x - 3, y - 3, x + w + 2, y - 2, CORAL_LIGHT);
        g.fill(x - 3, y - 3, x - 2, y + h + 2, CORAL_LIGHT);
        g.fill(x - 2, y + h + 2, x + w + 3, y + h + 3, CORAL_DARK);
        g.fill(x + w + 2, y - 2, x + w + 3, y + h + 3, CORAL_DARK);
        g.fill(x, y, x + w, y + h, PAPER);
    }

    /** A sunken square like a chest slot, for item icons. */
    static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT_DARK);
        g.fill(x + 1, y + 1, x + 18, y + 18, WHITE);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_FACE);
    }

    /** A sunken frame around an area (the map), dark on the top and left, white on the bottom and right. */
    static void sunken(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w, y, SLOT_DARK);
        g.fill(x - 1, y - 1, x, y + h, SLOT_DARK);
        g.fill(x, y + h, x + w + 1, y + h + 1, WHITE);
        g.fill(x + w, y, x + w + 1, y + h + 1, WHITE);
    }

    static final ResourceLocation BUNGEE = ResourceLocation.fromNamespaceAndPath("neoplexcore", "bungee");

    /** A screen title: big dark Bungee letters with a short coral underline. */
    void title(GuiGraphics g, int x, int y, String text) {
        Component c = Component.literal(text.toUpperCase(java.util.Locale.ROOT)).withStyle(st -> st.withFont(BUNGEE));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(1.6f, 1.6f, 1f);
        g.drawString(font, c, 0, 0, INK, false);
        g.pose().popPose();
        g.fill(x, y + 17, x + Math.round(font.width(c) * 1.6f), y + 19, CORAL);
    }

    /** Coral button for the main action: ink outline, light top edge, dark bottom edge. */
    void mainButton(GuiGraphics g, int x, int y, int w, int h, boolean hover, String label) {
        g.fill(x, y, x + w, y + h, INK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hover ? 0xFFFF9A75 : CORAL);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, CORAL_LIGHT);
        g.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, CORAL_DARK);
        g.drawString(font, label, x + (w - font.width(label)) / 2 + 1, y + 6, CORAL_DARK, false);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 5, WHITE, false);
    }

    /** White button: ink outline, bevelled face that turns light coral on hover. */
    void plainButton(GuiGraphics g, int x, int y, int w, int h, boolean hover, String label) {
        g.fill(x, y, x + w, y + h, INK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hover ? HOVER_FACE : WHITE);
        g.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, hover ? CORAL_LIGHT : LINE);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 5, INK, false);
    }

    /** A small paper note by the mouse: first line in ink, the rest grey. */
    void tooltip(GuiGraphics g, List<String> lines, int mx, int my) {
        int tw = 0;
        for (String l : lines) tw = Math.max(tw, font.width(l));
        int th = lines.size() * 10 + 6, tx = mx + 12, ty = my - 4;
        if (tx + tw + 10 > width) tx = mx - tw - 18;
        if (ty + th + 4 > height) ty = height - th - 4;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(tx - 1, ty, tx + tw + 9, ty + th, INK);
        g.fill(tx, ty - 1, tx + tw + 8, ty + th + 1, INK);
        g.fill(tx, ty, tx + tw + 8, ty + th, PAPER);
        g.fill(tx, ty, tx + 2, ty + th, tipColor == 0 ? CORAL : tipColor);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), tx + 6, ty + 4 + i * 10, i == 0 ? INK : GREY, false);
        g.pose().popPose();
    }

    /** What the mouse is over, shown after everything else is drawn. */
    static List<String> tip;
    static int tipColor;

    static void stitches(GuiGraphics g, int x, int y, int w, int h) {
        for (int i = 0; i < w; i += 4) { g.fill(x + i, y, x + i + 2, y + 1, 0x99FFFFFF); g.fill(x + i, y + h - 1, x + i + 2, y + h, 0x99FFFFFF); }
    }

    /** A round ring behind an item icon, light or coral, like the quest book's circles. */
    static void ring(GuiGraphics g, int x, int y, boolean on) {
        int col = on ? CORAL : 0xFFE6DED2;
        int[] span = {6, 4, 2, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 2, 4, 6}; // a 20 px circle, row by row
        for (int i = 0; i < 20; i++) {
            int si = i < 1 ? 0 : i > 18 ? 17 : i - 1;
            int inset = i == 0 || i == 19 ? 7 : span[si];
            g.fill(x + inset, y + i, x + 20 - inset, y + i + 1, col);
        }
        int[] inner = {5, 3, 2, 1, 1, 0, 0, 0, 0, 0, 0, 1, 1, 2, 3, 5};
        for (int i = 0; i < 16; i++) g.fill(x + 2 + inner[i], y + 2 + i, x + 18 - inner[i], y + 3 + i, WHITE);
    }

    private int maxScroll, lastContentH;
    private Component reply;
    private long replyAt;

    /** A server reply that arrived while the menu is open, shown at its foot since chat is hidden behind it. */
    void reply(Component message) {
        String text = message.getString();
        if (text.startsWith("\u258D")) text = text.substring(1).stripLeading(); // the chat marker has no glyph here
        reply = Component.literal(text);
        replyAt = net.minecraft.Util.getMillis();
    }

    private void run(String command) {
        if (command.equals("\u0000input")) { submitInput(); return; }
        if (command.startsWith(MenuPayload.PAGE)) {
            page = command.substring(MenuPayload.PAGE.length());
            if (onLand()) LandMap.adoptPage(page); else scroll = 0;
            request(tab, page);
            return;
        }
        if (command.startsWith(MenuPayload.CONFIRM)) {
            String[] parts = command.substring(MenuPayload.CONFIRM.length()).split("\\|", 4);
            if (parts.length == 4) { asking = parts; return; }
        }
        send(command);
    }

    private void send(String command) {
        if (minecraft == null || minecraft.player == null || command.isEmpty()) return;
        minecraft.player.connection.sendCommand(command);
        if (command.startsWith("land buy") || command.startsWith("land sell") || (command.startsWith("gov building ") && (command.startsWith("gov building new ") || command.endsWith(" extend")))) { LandMap.clearPicked(); page = LandMap.page(); }
        if (command.startsWith("gov building new ")) page = ""; // back to the list, where the new building shows
        refreshIn = 6; // ask for fresh numbers once the command has run
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (asking == null && input != null && input.visible) {
            boolean in = mx >= input.getX() && mx <= input.getX() + input.getWidth() && my >= input.getY() && my <= input.getY() + input.getHeight();
            input.setFocused(in);
            if (in) { input.mouseClicked(mx, my, button); return true; }
        }
        if (asking == null && onLand() && LandMap.mousePressed(mx, my, button)) {
            String c = LandMap.takeCommand();
            if (c != null) run(c);
            return true;
        }
        if (button == 0) {
            for (Hit h : hits) {
                if (mx >= h.x0() && mx <= h.x1() && my >= h.y0() && my <= h.y1()) {
                    h.action().run();
                    if (minecraft != null) minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (input != null && input.isFocused()) return input.charTyped(c, mods);
        return super.charTyped(c, mods);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (asking == null && LandMap.mouseDragged(mx, my)) return true;
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (LandMap.mouseReleased(mx, my)) return true;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (asking != null) return true;
        if (onLand() && LandMap.mouseScrolled(mx, my, dy)) return true;
        scroll = Math.max(0, Math.min(maxScroll, scroll - dy * 22));
        return true;
    }
}

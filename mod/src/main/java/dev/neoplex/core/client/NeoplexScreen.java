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
    /** The folder look: cream buttons with tan edges, peach tabs, lined paper. */
    static final int CREAM = 0xFFFBF6EE, TAN = 0xFFD9C7B0, TAN_DARK = 0xFFC4B096, RULE = 0xFFEEE5D7, MARGIN = 0xFFFFCAB8,
            CORAL_MID = 0xFFF67A50, CORAL_DEEP = 0xFFD6643E, TAB_FACE = 0xFFEC9676, TAB_TEXT = 0xFF78321C, STAMP_GREEN = 0xFF2E8B4E, STAMP_RED = 0xFFC8402E;
    static final float TILT = 1.3f;
    static final int LINE_H = 12;
    static final ResourceLocation FOLDER_TEX = ResourceLocation.fromNamespaceAndPath("neoplexcore", "textures/gui/folder.png"),
            PENCIL_TEX = ResourceLocation.fromNamespaceAndPath("neoplexcore", "textures/gui/pencil.png"),
            SPECKLE_TEX = ResourceLocation.fromNamespaceAndPath("neoplexcore", "textures/gui/speckle.png");

    /** The folder is drawn turned a little; the mouse is turned back the same way so clicks land where they look. */
    private float tiltCx, tiltCy;
    private double[] untilt(double mx, double my) {
        double a = Math.toRadians(-TILT), dx = mx - tiltCx, dy = my - tiltCy;
        return new double[] {tiltCx + dx * Math.cos(a) - dy * Math.sin(a), tiltCy + dx * Math.sin(a) + dy * Math.cos(a)};
    }
    /** How raised each tab is, 0 to 1, so switching tabs animates; and when the page last changed. */
    private final float[] lift = new float[16];
    private long lastFrame, switchedAt;
    /** Bounties page: sort placed bounties by name (0) or by price (1). */
    private static int bountySort;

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
    public void render(GuiGraphics g, int mx0, int my0, float delta) {
        super.render(g, mx0, my0, delta);
        g.fill(0, 0, width, height, 0x60101014); // darker than the blur alone, so the paper reads over bright sky
        current = this;
        hits.clear();
        tip = null; tipColor = 0;
        cornerInfo = null;
        edgeAction = null; backRow = null; choices.clear();
        showSort = false;
        boolean inputShown = false;
        int w = Math.min(onLand() ? 640 : 440, width - 64), left = (width - w) / 2, top = height < 420 ? 60 : Math.max(60, height / 2 - 100);
        int fullBottom = height - 20;
        boolean tight = onLand() && fullBottom - 22 - (top + 18) < 250; // small windows: no title on the Land page, so Buy fits under the map
        int panelBottom = onLand() || lastContentH <= 0 ? fullBottom : Math.min(fullBottom, top + 18 + lastContentH + 26);
        int px = left - 14, py = top - 22, pw = w + 28, ph = panelBottom - py; // the page
        int fx = px - 12, fy = py - 12, fw = pw + 24, fh = ph + 24;           // the folder around it
        tiltCx = fx + fw / 2f; tiltCy = fy + fh / 2f;
        double[] um = untilt(mx0, my0);
        int mx = (int) Math.floor(um[0]), my = (int) Math.floor(um[1]);

        g.pose().pushPose();
        g.pose().translate(tiltCx, tiltCy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(TILT));
        g.pose().translate(-tiltCx, -tiltCy, 0);

        if (data == null || data.tabs().isEmpty()) {
            folder(g, fx, fy, fw, fh);
            page(g, px, py, pw, ph, py + 30);
            g.drawCenteredString(font, "Loading…", width / 2, height / 2, GREY);
            g.pose().popPose();
            return;
        }

        // tabs behind the folder's top edge, then the folder, then the open tab's foot joined to it
        long now = net.minecraft.Util.getMillis();
        float dt = lastFrame == 0 ? 1 : Math.min(1f, (now - lastFrame) / 60f); // about 0.15 s from flat to raised
        lastFrame = now;
        int n = Math.min(data.tabs().size(), lift.length);
        int[] tx0 = new int[n], tws = new int[n];
        int tx = fx + fw - 14;
        int full = 0;
        for (int i = 0; i < n; i++) full += font.width(data.tabs().get(i).title()) + 35;
        tabsIconOnly = full > fw - 28; // small windows: the closed tabs show only their icons
        for (int i = n - 1; i >= 0; i--) {
            String t = data.tabs().get(i).title();
            int tw = tabsIconOnly && i != tab ? 26 : font.width(t) + 32;
            tx -= tw; tx0[i] = tx; tws[i] = tw; tx -= 3;
            lift[i] += ((i == tab ? 1f : 0f) - lift[i]) * dt;
        }
        shadow(g, fx, fy, fw, fh);
        for (int i = 0; i < n; i++) drawTab(g, i, tx0[i], tws[i], fy, mx, my);
        folder(g, fx, fy, fw, fh);
        for (int i = 0; i < n; i++) if (lift[i] > 0.02f) g.fill(tx0[i] + 1, fy - 1, tx0[i] + tws[i] - 1, fy + 3, CORAL);

        // the page slides in a touch when the tab changes
        float st = Math.min(1f, (now - switchedAt) / 150f);
        int slide = 0; // no page animation (user: keep it plain)
        int areaTop = tight ? top - 12 : top + 18, areaBottom = panelBottom - 22;
        int y = areaTop - (int) scroll + slide;
        page(g, px, py, pw, ph, y);
        if (!tight) title(g, left + (previewTop ? topBack(g, left, top, mx, my) : 0), top - 13 + slide, data.tabs().get(tab).title());

        boolean showReply = reply != null && now - replyAt < 10000;
        g.enableScissor(left - 4, areaTop - 2, left + w + 4, areaBottom);
        int contentStart = y;
        int mapEnd = Integer.MIN_VALUE;
        List<MenuPayload.Row> rows = new ArrayList<>();
        for (MenuPayload.Row r0 : data.tabs().get(tab).rows())
            rows.add(r0.kind() == MenuPayload.NOTE || r0.kind() == MenuPayload.MAP || r0.kind() == MenuPayload.INPUT || r0.kind() == MenuPayload.SWATCH || r0.kind() == MenuPayload.BAR || r0.kind() == MenuPayload.CHART ? r0 : r0.titled());
        boolean bounties = data.tabs().get(tab).title().equals("Bounties");
        if (bounties) sortBounties(rows);
        takeSpots(rows, tight);
        for (int ri = 0; ri < rows.size(); ri++) {
            MenuPayload.Row r = rows.get(ri);
            switch (r.kind()) {
                case MenuPayload.HEADING -> {
                    if (onLand() && LandMap.compact(areaTop, areaBottom)) continue;
                    List<MenuPayload.Row> acts = new ArrayList<>();
                    for (int k = rows.indexOf(r) + 1; k < rows.size() && rows.get(k).kind() == MenuPayload.ACTION; k++) acts.add(rows.get(k));
                    if (r.label().equalsIgnoreCase(data.tabs().get(tab).title())) { // the title already names the tab: its count goes on the folder's corner label
                        if (!r.value().isEmpty()) cornerInfo = r.value();
                        showSort = bounties && rows.stream().filter(x -> x.kind() == MenuPayload.ROW).count() > 1;
                        continue;
                    }
                    if (tab == 0 && minecraft != null && minecraft.player != null) { // you: a taped photo, your name, your status stamped in the corner
                        int cy = y + 30; // middle of the photo
                        photo(g, left + 2, cy - 22);
                        int nx = left + 60;
                        Component nm = Component.literal(r.label().toUpperCase(java.util.Locale.ROOT)).withStyle(s -> s.withFont(BUNGEE));
                        g.pose().pushPose();
                        g.pose().translate(nx, cy - 8, 0);
                        g.pose().scale(1.8f, 1.8f, 1f);
                        g.drawString(font, nm, 1, 1, 0xFFDECCB6, false);
                        g.drawString(font, nm, 0, 0, INK, false);
                        g.pose().popPose();
                        if (!r.value().isEmpty()) stamp(g, r.value(), value(r.color()) == INK ? GREY : value(r.color()), left + w - 4, cy - 1 - (int) Math.round((left + w - 60 - nx - 40) * Math.tan(Math.toRadians(TILT))), mx, my);
                        int ex = nx; // anything but the main button (Pay Debt) under the name
                        for (int k = 0; k < acts.size(); k++) {
                            int bw = font.width(acts.get(k).label()) + 20;
                            drawButton(g, acts.get(k).label(), acts.get(k).command(), ex, cy + 10, bw, 16, mx, my, areaTop, areaBottom);
                            ex += bw + 6;
                        }
                        y += 60;
                        divider(g, left + 30, left + w - 30, y + 6);
                        y += 12;
                        continue;
                    }
                    // any other heading: the name a little bigger, its value beside it, buttons on the right
                    int hx = left;
                    g.pose().pushPose();
                    g.pose().translate(hx, y + 8, 0);
                    g.pose().scale(1.5f, 1.5f, 1f);
                    g.drawString(font, r.label(), 0, 0, INK, false);
                    g.pose().popPose();
                    int nameEnd = hx + Math.round(font.width(r.label()) * 1.5f);
                    if (!r.value().isEmpty()) {
                        if (acts.isEmpty()) g.drawString(font, r.value(), left + w - font.width(r.value()), y + 16, value(r.color()), false);
                        else { g.drawString(font, r.value(), nameEnd + 10, y + 16, value(r.color()), false); nameEnd += 10 + font.width(r.value()); }
                    }
                    int need = 0;
                    for (MenuPayload.Row a : acts) need += font.width(a.label()) + 26;
                    boolean below = !acts.isEmpty() && left + w - need < nameEnd + 8;
                    if (below) y += 24;
                    int ax = left + w;
                    for (MenuPayload.Row a : acts) {
                        int bw = font.width(a.label()) + 20;
                        ax -= bw;
                        drawButton(g, a.label(), a.command(), ax, y + 3, bw, 18, mx, my, areaTop, areaBottom);
                        ax -= 6;
                    }
                    y += 24;
                }
                case MenuPayload.SECTION -> {
                    if (r.label().isEmpty()) { divider(g, left + 30, left + w - 30, y + 6); y += 12; continue; } // a skipped line with a pencil line in it
                    if (y > contentStart + 2) divider(g, left + 30, left + w - 30, y + 6);
                    g.drawString(font, r.label(), left, y + 16, CORAL_TEXT, false);
                    y += 24;
                }
                case MenuPayload.ROW -> {
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    boolean faded = r.color() == 0xB8B8B9 && !ic.isEmpty(); // an item sold elsewhere: greyed out, says where on hover
                    if (!ic.isEmpty()) { g.renderItem(ic, left, y - 2); lx += 22; }
                    if (faded) {
                        g.pose().pushPose(); g.pose().translate(0, 0, 200);
                        g.fill(left - 1, y - 3, left + 17, y + 15, 0xB0FBF6EE);
                        g.pose().popPose();
                        if (mx >= left && mx <= left + w && my >= y - 2 && my < y + 14 && my >= areaTop && my < areaBottom) tip = List.of(r.label(), r.value());
                    }
                    g.drawString(font, r.label(), lx, y + 4, GREY, false);
                    String v = r.value();
                    int right = left + w;
                    if (ri + 1 < rows.size() && rows.get(ri + 1).kind() == MenuPayload.BUTTON && rows.get(ri + 1).label().startsWith("Remove ")) { // the row's own button, at its end
                        int bw = font.width("Remove") + 16;
                        right -= bw;
                        drawButton(g, "Remove", rows.get(++ri).command(), right, y - 1, bw, 16, mx, my, areaTop, areaBottom);
                        right -= 8;
                    }
                    int maxV = right - lx - font.width(r.label()) - 12;
                    if (font.width(v) > maxV && maxV > 20) v = font.plainSubstrByWidth(v, maxV - 6) + "…";
                    g.drawString(font, v, right - font.width(v), y + 4, value(r.color()), false);
                    y += 24;
                }
                case MenuPayload.BUTTON -> { // buttons that follow each other share a line
                    int bx = left;
                    for (int k = ri; k < rows.size() && rows.get(k).kind() == MenuPayload.BUTTON; k++) {
                        ri = k;
                        String label = buttonLabel(rows.get(k));
                        int bw = font.width(label) + 20;
                        if (bx > left && bx + bw > left + w) { bx = left; y += 24; }
                        drawButton(g, label, rows.get(k).command(), bx, y + 3, bw, 18, mx, my, areaTop, areaBottom);
                        bx += bw + 6;
                    }
                    y += 24;
                }
                case MenuPayload.NOTE -> { // explanations: smaller and grey, one per page line
                    if (tight && r.label().startsWith("Click the map")) continue; // the how-to note, where there's no room
                    for (FormattedCharSequence line : font.split(Component.literal(r.label()), Math.round(w / 0.75f))) {
                        smallText(g, line, left, y + 6, GREY);
                        y += LINE_H;
                    }
                }
                case MenuPayload.LINK -> {
                    boolean hover = mx >= left && mx <= left + w && my >= y - 2 && my < y + 14 && my >= areaTop && my < areaBottom;
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    if (!ic.isEmpty()) { g.renderItem(ic, left, y - 2); lx += 22; }
                    g.drawString(font, r.label(), lx, y + 4, hover ? CORAL_TEXT : INK, false);
                    if (hover) divider(g, lx, left + w, y + 13);
                    String v = r.value();
                    int maxV = w - (lx - left) - font.width(r.label()) - 26;
                    if (font.width(v) > maxV && maxV > 20) v = font.plainSubstrByWidth(v, maxV - 6) + "…";
                    g.drawString(font, "›", left + w - font.width("›"), y + 4, hover ? CORAL_TEXT : DIM, false);
                    g.drawString(font, v, left + w - 10 - font.width(v), y + 4, value(r.color()), false);
                    if (y + 14 > areaTop && y < areaBottom) { String c = r.command(); hits.add(new Hit(left - 4, Math.max(y - 2, areaTop), left + w + 4, Math.min(y + 14, areaBottom), () -> run(c))); }
                    y += 24;
                }
                case MenuPayload.INPUT -> {
                    g.drawString(font, r.label(), left, y + 4, GREY, false);
                    String saveLabel = r.icon().isEmpty() ? "Save" : r.icon(); // an input row's icon field names its button
                    int bw = font.width(saveLabel) + 20;
                    int iw = Math.min(180, w - font.width(r.label()) - bw - 24);
                    int ifx = left + w - bw - 8 - iw;
                    input.setX(ifx + 4); input.setY(y + 2); input.setWidth(iw - 8);
                    input.visible = y >= areaTop && y + 16 <= areaBottom;
                    inputShown = input.visible;
                    inputCommand = r.command();
                    if (input.visible) {
                        rounded(g, ifx, y - 3, iw, 18, input.isFocused() ? CORAL : TAN_DARK);
                        rounded(g, ifx + 1, y - 2, iw - 2, 16, WHITE);
                        if (input.isFocused()) input.render(g, mx, my, delta);
                        else g.drawString(font, font.plainSubstrByWidth(input.getValue(), iw - 8), ifx + 4, y + 2, INK, false);
                    }
                    drawButton(g, saveLabel, "\u0000input", left + w - bw, y - 3, bw, 18, mx, my, areaTop, areaBottom);
                    y += 24;
                }
                case MenuPayload.MAP -> {
                    LandMap.above = y - contentStart;
                    int mh = LandMap.render(g, font, left, y + 2, w, mx, my, r.value(), r.label(), areaTop, areaBottom) + 2;
                    y += (mh + LINE_H - 1) / LINE_H * LINE_H;
                    mapEnd = y;
                }
                case MenuPayload.SWATCH -> {
                    String[] names = r.label().split("\\|"), hex = r.value().split(",");
                    int sx = left;
                    for (int k = 0; k < hex.length && k < names.length; k++) {
                        int col;
                        try { col = 0xFF000000 | Integer.parseInt(hex[k], 16); } catch (NumberFormatException e) { continue; }
                        boolean picked = k == r.color();
                        boolean hover = mx >= sx && mx < sx + 16 && my >= y && my < y + 16 && my >= areaTop && my < areaBottom;
                        if (picked) rounded(g, sx - 2, y - 2, 20, 20, CORAL);
                        rounded(g, sx, y, 16, 16, col);
                        if (hover) { tip = List.of(names[k], picked ? "Your Color" : "Click to Use"); }
                        String cmd = r.command().replace("{}", names[k]);
                        if (y + 16 > areaTop && y < areaBottom && !picked) hits.add(new Hit(sx, y, sx + 16, y + 16, () -> run(cmd)));
                        sx += 22;
                    }
                    y += 24;
                }
                case MenuPayload.BAR -> { // stock against a normal amount: coral when short, green around normal
                    long have = 0, normal = 1;
                    try { String[] f = r.value().split("/"); have = Long.parseLong(f[0]); normal = Math.max(1, Long.parseLong(f[1])); } catch (Exception ignored) {}
                    int bw = w, bx = left, by = y + 2;
                    rounded(g, bx, by, bw, 8, TAN);
                    rounded(g, bx + 1, by + 1, bw - 2, 6, CREAM);
                    float f = Math.min(1f, have / (2f * normal)); // the middle of the bar is "normal"
                    int fill = Math.round((bw - 2) * f);
                    int col = f < 0.25f ? CORAL : f < 0.75f ? 0xFF7ED69B : 0xFF5BAE76;
                    if (fill > 0) g.fill(bx + 1, by + 1, bx + 1 + fill, by + 7, col);
                    g.fill(bx + bw / 2, by - 2, bx + bw / 2 + 1, by + 10, DIM);
                    smallText(g, Component.literal("Normal").getVisualOrderText(), bx + bw / 2 - 12, by + 11, DIM);
                    y += 24;
                }
                case MenuPayload.CHART -> { // the last week, a thin coral line over pencil grid lines
                    String[] f = r.value().split(",", -1);
                    double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
                    double[] v = new double[f.length];
                    for (int k = 0; k < f.length; k++) {
                        try { v[k] = f[k].isEmpty() ? Double.NaN : Double.parseDouble(f[k]); } catch (NumberFormatException e) { v[k] = Double.NaN; }
                        if (!Double.isNaN(v[k])) { lo = Math.min(lo, v[k]); hi = Math.max(hi, v[k]); }
                    }
                    y += 8; // clear of the heading above
                    int ch = 64, cx0 = left + 28, cw = w - 28;
                    for (int k = 0; k <= 2; k++) g.fill(cx0, y + k * ch / 2, cx0 + cw, y + k * ch / 2 + 1, LINE);
                    if (lo <= hi) {
                        if (hi - lo < 1e-6) { hi += 0.5; lo = Math.max(0, lo - 0.5); }
                        String hiS = unit(hi), loS = unit(lo);
                        smallText(g, Component.literal(hiS).getVisualOrderText(), left, y - 2, DIM);
                        smallText(g, Component.literal(loS).getVisualOrderText(), left, y + ch - 6, DIM);
                        int lx0 = -1, ly0 = -1;
                        for (int k = 0; k < v.length; k++) {
                            if (Double.isNaN(v[k])) { lx0 = -1; continue; }
                            int x = cx0 + (v.length == 1 ? 0 : k * (cw - 1) / (v.length - 1));
                            int yy = y + ch - 1 - (int) Math.round((v[k] - lo) / (hi - lo) * (ch - 2));
                            if (lx0 >= 0) line(g, lx0, ly0, x, yy, CORAL);
                            lx0 = x; ly0 = yy;
                        }
                        if (lx0 >= 0) rounded(g, lx0 - 2, ly0 - 2, 4, 4, CORAL_DEEP);
                    }
                    smallText(g, Component.literal("7 Days Ago").getVisualOrderText(), cx0, y + ch + 3, DIM);
                    String nowL = "Now";
                    smallText(g, Component.literal(nowL).getVisualOrderText(), cx0 + cw - Math.round(font.width(nowL) * 0.75f), y + ch + 3, DIM);
                    y += ch + 16;
                }
                default -> {}
            }
        }
        g.disableScissor();
        if (!inputShown && input != null) { input.visible = false; if (input.isFocused()) input.setFocused(false); }
        int contentH = y - contentStart;
        if (mapEnd != Integer.MIN_VALUE) LandMap.reserve = y - mapEnd; // what comes after the map (notes, Buy) must fit under it
        lastContentH = contentH;
        maxScroll = Math.max(0, contentH - (areaBottom - areaTop));
        if (scroll > maxScroll) scroll = maxScroll;

        if (showSort) { // Sort By Name | Price, on the title's line
            int bx = left + w;
            String[] names = {"Price", "Name"};
            for (int k = 0; k < 2; k++) {
                int sortKey = k == 0 ? 1 : 0;
                int bw = font.width(names[k]) + 14;
                bx -= bw;
                boolean hv = mx >= bx && mx <= bx + bw && my >= top - 12 && my <= top + 4;
                pill(g, bx, top - 12 + slide, bw, 16, names[k], bountySort == sortKey, hv);
                hits.add(new Hit(bx, top - 12, bx + bw, top + 4, () -> bountySort = sortKey));
                bx -= 4;
            }
            smallText(g, "Sort By", bx - 2 - Math.round(font.width("Sort By") * 0.75f), top - 7 + slide, GREY);
        }
        int cx = left + w; // what the page shows (which market, borders on or off), always on the title's line
        if (previewTop && edgeAction != null) {
            int bw = font.width(edgeAction.label()) + 20;
            cx -= bw;
            String c = edgeAction.command();
            pill(g, cx, top - 13, bw, 18, edgeAction.label(), true, mx >= cx && mx <= cx + bw && my >= top - 13 && my <= top + 5);
            hits.add(new Hit(cx, top - 13, cx + bw, top + 5, () -> run(c)));
            cx -= 8;
        }
        for (MenuPayload.Row a : choices) {
            boolean on = a.label().startsWith("\u2022 ") || a.command().equals(MenuPayload.CLIENT_BORDERS) && ClientConfig.BORDERS.get();
            String label = buttonLabel(a).replace("\u2022 ", "");
            int bw = font.width(label) + 14, bx = cx - bw;
            pill(g, bx, top - 12, bw, 16, label, on, mx >= bx && mx <= cx && my >= top - 12 && my <= top + 4);
            hits.add(new Hit(bx, top - 12, cx, top + 4, () -> run(a.command())));
            cx = bx - 4;
        }
        // the folder's bottom edge: Back (or the page's count) on the left, the page's main button on the right
        int ey = fy + fh - 10, edgeEnd = fx + 18;
        if (backRow != null && !previewTop) edgeEnd += edgeButton(g, "\u2039 " + backRow.label(), backRow.command(), edgeEnd, false, ey, fw, mx, my) + 6;
        int mainW = edgeAction == null || previewTop ? 0 : edgeButton(g, edgeAction.label(), edgeAction.command(), fx + fw - 18, true, ey, fx + fw - 24 - edgeEnd, mx, my);
        if (cornerInfo != null && edgeEnd + cornerWidth(cornerInfo) + 6 <= fx + fw - 18 - mainW) cornerLabel(g, edgeEnd, ey, cornerInfo);
        if (showReply) {
            int ry = panelBottom - 26;
            var lines = font.split(reply, w);
            int bottom = ry + (lines.size() > 1 ? 21 : 11);
            g.pose().pushPose();
            g.pose().translate(0, 0, 300); // above item icons
            note(g, left - 4, ry - 4, w + 8, bottom - ry + 6, CORAL);
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), left + 4, ry + i * 10, INK, false);
            g.pose().popPose();
        }
        if (tip != null && asking == null) tooltip(g, tip, mx, my);
        g.pose().popPose();
        if (asking != null) drawConfirm(g, mx0, my0);
    }

    private String cornerInfo;
    static NeoplexScreen current;
    /** Every page has the same spots: Back at the folder's bottom left, the main button at its bottom right, choices on the title's line. */
    private MenuPayload.Row edgeAction, backRow;
    private final List<MenuPayload.Row> choices = new ArrayList<>();
    static boolean previewTop; // TEMPORARY: the other layout in the pictures
    private int topBack(GuiGraphics g, int left, int top, int mx, int my) {
        for (MenuPayload.Row r : data.tabs().get(tab).rows()) if (r.kind() == MenuPayload.BACK) {
            int bw = font.width("\u2039 " + r.label()) + 16;
            pill(g, left, top - 12, bw, 16, "\u2039 " + r.label(), false, false);
            return bw + 8;
        }
        return 0;
    }

    /** Takes the rows that have a fixed spot out of the page, so they never scroll away or move between pages. */
    private void takeSpots(List<MenuPayload.Row> rows, boolean noTitle) {
        for (MenuPayload.Row r : rows) if (r.kind() == MenuPayload.BACK) { backRow = r; break; }
        rows.removeIf(r -> r.kind() == MenuPayload.BACK);
        List<MenuPayload.Row> acts = rows.stream().filter(r -> r.kind() == MenuPayload.ACTION).toList();
        if (acts.stream().anyMatch(a -> a.label().startsWith("\u2022 "))) { choices.addAll(acts); rows.removeAll(acts); } // pages to pick from
        else if (!acts.isEmpty()) { edgeAction = acts.get(0); rows.remove(edgeAction); }
        List<MenuPayload.Row> buttons = rows.stream().filter(r -> r.kind() == MenuPayload.BUTTON).toList();
        if (!noTitle) for (MenuPayload.Row b : buttons) if (b.command().equals(MenuPayload.CLIENT_BORDERS)) { choices.add(b); rows.remove(b); }
        if (edgeAction != null) return;
        List<MenuPayload.Row> main = buttons.stream().filter(b -> isMain(b.label())).toList();
        if (main.isEmpty()) main = buttons.stream().filter(b -> b.label().startsWith("Give Up ")).toList();
        if (main.size() == 1) { edgeAction = main.get(0); rows.remove(edgeAction); } // several equal ones (Make a Market, a Bank...) stay together on the page
    }

    private static String buttonLabel(MenuPayload.Row r) {
        return r.command().equals(MenuPayload.CLIENT_BORDERS) ? (ClientConfig.BORDERS.get() ? "Show Borders: On" : "Show Borders: Off") : r.label();
    }
    private boolean showSort, tabsIconOnly;

    /** Placed bounties, by name or by price; the rest of the page stays where it is. */
    private static void sortBounties(List<MenuPayload.Row> rows) {
        int i = 0;
        while (i < rows.size()) {
            if (rows.get(i).kind() != MenuPayload.ROW) { i++; continue; }
            int j = i;
            while (j < rows.size() && rows.get(j).kind() == MenuPayload.ROW) j++;
            List<MenuPayload.Row> run = new ArrayList<>(rows.subList(i, j));
            run.sort(bountySort == 1
                    ? java.util.Comparator.comparingLong((MenuPayload.Row r) -> -digits(r.value())).thenComparing(r -> r.label().toLowerCase(java.util.Locale.ROOT))
                    : java.util.Comparator.comparing((MenuPayload.Row r) -> r.label().toLowerCase(java.util.Locale.ROOT)));
            for (int k = i; k < j; k++) rows.set(k, run.get(k - i));
            i = j;
        }
    }

    private static long digits(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) { if (Character.isDigit(c)) b.append(c); else if (b.length() > 0 && c != ',') break; }
        try { return b.length() == 0 ? 0 : Long.parseLong(b.toString()); } catch (NumberFormatException e) { return 0; }
    }

    private void drawTab(GuiGraphics g, int i, int x, int w, int edge, int mx, int my) {
        float r = lift[i];
        int h = Math.round(19 + 6 * r);
        int y0 = edge - h;
        boolean hover = i != tab && mx >= x && mx <= x + w && my >= y0 && my <= edge;
        int face = lerp(hover ? 0xFFF3A888 : TAB_FACE, CORAL, r);
        g.fill(x + 2, y0, x + w - 2, edge + 4, CORAL_DARK);
        g.fill(x, y0 + 2, x + w, edge + 4, CORAL_DARK);
        g.fill(x + 1, y0 + 1, x + w - 1, y0 + 2, CORAL_DARK);
        g.fill(x + 2, y0 + 1, x + w - 2, edge + 4, face);
        g.fill(x + 1, y0 + 2, x + w - 1, edge + 4, face);
        g.fill(x + 3, y0 + 1, x + w - 3, y0 + 3, lerp(0xFFF4B096, CORAL_LIGHT, r));
        ItemStack ic = icon(tabIcon(data.tabs().get(i).title()));
        if (!ic.isEmpty()) g.renderItem(ic, x + 5, y0 + 3 + Math.round(r));
        String t = data.tabs().get(i).title();
        if (w > 26) {
            if (r > 0.5f) g.drawString(font, t, x + 25, y0 + 9, CORAL_DARK, false);
            g.drawString(font, t, x + 24, y0 + 8, lerp(TAB_TEXT, WHITE, r), false);
        } else if (hover) tip = List.of(t);
        final int idx = i;
        hits.add(new Hit(x, y0, x + w, edge, () -> {
            if (tab != idx || !page.isEmpty()) {
                if (tab != idx) switchedAt = net.minecraft.Util.getMillis();
                tab = idx; scroll = 0; page = data.tabs().get(idx).title().equals("Land") ? LandMap.page() : ""; request(tab, page);
            }
        }));
    }

    static String tabIcon(String title) {
        return switch (title) {
            case "Status" -> "minecraft:name_tag";
            case "Land" -> "minecraft:map";
            case "Bounties" -> "minecraft:iron_sword";
            case "Prices" -> "minecraft:gold_ingot";
            case "Government" -> "minecraft:bell";
            case "Admin" -> "minecraft:comparator";
            default -> "minecraft:paper";
        };
    }

    static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0xFF000000;
        for (int s = 0; s < 24; s += 8) {
            int ca = a >> s & 255, cb = b >> s & 255;
            r |= Math.round(ca + (cb - ca) * t) << s;
        }
        return r;
    }

    /** A soft shadow under the folder. */
    static void shadow(GuiGraphics g, int x, int y, int w, int h) {
        for (int k = 1; k <= 6; k++) g.fill(x + 2 + k, y + 4 + k, x + w + k, y + h + k, (0x16 - k * 2) << 24);
    }

    /** The coral folder: dark edge with rounded corners and a dithered cover. */
    static void folder(GuiGraphics g, int x, int y, int w, int h) {
        rounded(g, x, y, w, h, CORAL_DARK);
        for (int ty = y + 1; ty < y + h - 1; ty += 16)
            for (int tx = x + 1; tx < x + w - 1; tx += 16)
                g.blit(FOLDER_TEX, tx, ty, 0, 0, Math.min(16, x + w - 1 - tx), Math.min(16, y + h - 1 - ty), 16, 16);
        g.fill(x + 3, y + 1, x + w - 3, y + 3, CORAL_LIGHT);
        g.fill(x + 8, y + 8, x + w - 8, y + 9, CORAL_DEEP);
        g.fill(x + 8, y + h - 9, x + w - 8, y + h - 8, CORAL_LIGHT);
    }

    /** Lined paper: a sheet peeking out behind, rules every 12 px lined up with the rows, a margin line and a folded corner. */
    static void page(GuiGraphics g, int x, int y, int w, int h, int firstLine) {
        g.fill(x + 3, y + 3, x + w + 3, y + h + 3, 0xFFCEBCA4);
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0xFFECE2D2);
        g.fillGradient(x, y, x + w, y + h, 0xFFFCF8F1, 0xFFF5EEE2);
        int k0 = Math.floorMod(firstLine - (y + 30), LINE_H);
        for (int ly = y + 30 + k0; ly < y + h - 6; ly += LINE_H) g.fill(x + 6, ly, x + w - 6, ly + 1, RULE);
        g.fill(x + 8, y + 3, x + 9, y + h - 3, MARGIN);
        int s = 12; // folded corner, bottom right
        for (int i = 0; i < s; i++) {
            g.fill(x + w - s + i, y + h - i - 1, x + w, y + h - i, 0xFFECE2D2);  // what's behind
            g.fill(x + w - s, y + h - i - 1, x + w - s + i, y + h - i, 0xFFE8DDCB); // the flap
            g.fill(x + w - s + i, y + h - i - 1, x + w - s + i + 1, y + h - i, 0xFFC4B096);
        }
    }

    /** A thin pencil line between sections. */
    static void divider(GuiGraphics g, int x0, int x1, int y) {
        if (x1 <= x0) return;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(PENCIL_TEX, x0, y - 1, x1 - x0, 3, 0, 0, 128, 3, 128, 3);
    }

    /** Smaller grey text for the less important bits. */
    void smallText(GuiGraphics g, String s, int x, int y, int color) { smallText(g, Component.literal(s).getVisualOrderText(), x, y, color); }
    void smallText(GuiGraphics g, FormattedCharSequence s, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Your face as a small photo taped to the page. */
    private void photo(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x + 20, y + 22, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(4f));
        g.pose().translate(-20, -22, 0);
        g.fill(2, 3, 42, 47, 0x30402818);
        g.fill(0, 0, 40, 44, 0xFFFCFAF6);
        g.renderOutline(0, 0, 40, 44, 0xFFB4A898);
        g.fill(4, 4, 36, 36, 0xFFC4E2F0);
        PlayerFaceRenderer.draw(g, minecraft.player.getSkin(), 4, 4, 32);
        g.pose().popPose();
        tape(g, x + 6, y + 1, -30f);
        tape(g, x + 34, y + 2, 25f);
    }

    private static void tape(GuiGraphics g, int cx, int cy, float deg) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(deg));
        g.fill(-9, -3, 9, 4, 0xB0EEE2C6);
        g.pose().popPose();
    }

    /** Settler or Drifter as a rubber stamp in the page's top-right corner; hover it for more. */
    private void stamp(GuiGraphics g, String label, int color, int right, int y, int mx, int my) {
        Component c = Component.literal(label.toUpperCase(java.util.Locale.ROOT)).withStyle(s -> s.withFont(BUNGEE));
        float sc = 1.9f;
        int tw = Math.round(font.width(c) * sc), w = tw + 18, h = 24, x = right - w;
        y -= h / 2;
        g.pose().pushPose();
        g.pose().translate(x + w / 2f, y + h / 2f, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-6f));
        g.pose().translate(-w / 2f, -h / 2f, 0);
        int ink = (color & 0xFFFFFF) | 0xE0000000;
        g.fill(2, 0, w - 2, 2, ink); g.fill(2, h - 2, w - 2, h, ink);
        g.fill(0, 2, 2, h - 2, ink); g.fill(w - 2, 2, w, h - 2, ink);
        g.fill(1, 1, 3, 3, ink); g.fill(w - 3, 1, w - 1, 3, ink); g.fill(1, h - 3, 3, h - 1, ink); g.fill(w - 3, h - 3, w - 1, h - 1, ink);
        g.pose().pushPose();
        g.pose().translate(9, 5, 0);
        g.pose().scale(sc, sc, 1f);
        g.drawString(font, c, 0, 0, ink, false);
        g.pose().popPose();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(SPECKLE_TEX, 0, 0, 0, 0, w, h, 64, 32); // worn ink
        g.pose().popPose();
        if (mx >= x && mx <= x + w && my >= y - 2 && my <= y + h + 2) tip = List.of(label, label.equals("Settler") ? "Insured: you keep your things when you die." : "Not insured: you drop what you carry.");
    }

    /**
     * A cream tab on the folder's bottom edge: the page's main button on the right, Back on the left. Falls back to the
     * plain font when the blocky one doesn't fit. Returns its width.
     */
    private int edgeButton(GuiGraphics g, String label, String cmd, int x, boolean fromRight, int y, int maxW, int mx, int my) {
        Component c = Component.literal(label.toUpperCase(java.util.Locale.ROOT)).withStyle(s -> s.withFont(BUNGEE));
        boolean arrows = label.startsWith("Switch to ") || label.startsWith("Become ");
        int pad = arrows ? 24 : 10, h = 16;
        if (font.width(c) + pad + 10 > maxW) c = Component.literal(label);
        int w = font.width(c) + pad + 10;
        if (fromRight) x -= w;
        boolean hover = mx >= x && mx <= x + w && my >= y && my <= y + h;
        g.fill(x + 1, y + 3, x + w + 1, y + h + 2, 0x40281408);
        rounded(g, x, y, w, h, CORAL_DARK);
        rounded(g, x + 1, y + 1, w - 2, h - 2, CORAL_LIGHT);
        rounded(g, x + 1, y + 1, w - 2, h - 3, hover ? 0xFFFFECE2 : CREAM);
        if (arrows) {
            int ax = x + 8, ay = y + 3;
            g.fill(ax, ay + 2, ax + 9, ay + 3, CORAL); g.fill(ax + 9, ay + 1, ax + 10, ay + 4, CORAL); g.fill(ax + 10, ay + 2, ax + 11, ay + 3, CORAL);
            g.fill(ax + 2, ay + 7, ax + 11, ay + 8, CORAL); g.fill(ax + 1, ay + 6, ax + 2, ay + 9, CORAL); g.fill(ax, ay + 7, ax + 1, ay + 8, CORAL);
        }
        g.drawString(font, c, x + pad, y + 4, CORAL_DARK, false);
        hits.add(new Hit(x, y, x + w, y + h, () -> run(cmd)));
        return w;
    }

    private int cornerWidth(String text) {
        return font.width(Component.literal(text.toUpperCase(java.util.Locale.ROOT)).withStyle(s -> s.withFont(BUNGEE))) + 16;
    }

    /** The count for this page in a small Bungee label on the folder's corner. */
    private void cornerLabel(GuiGraphics g, int x, int y, String text) {
        Component c = Component.literal(text.toUpperCase(java.util.Locale.ROOT)).withStyle(s -> s.withFont(BUNGEE));
        int w = font.width(c) + 16, h = 16;
        rounded(g, x, y, w, h, CORAL_DARK);
        rounded(g, x + 1, y + 1, w - 2, h - 3, INK);
        g.fill(x + 3, y + 1, x + w - 3, y + 2, 0xFF464646);
        g.drawString(font, c, x + 8, y + 4, CORAL_LIGHT, false);
    }

    /** A rectangle with its corner pixels cut, so it reads rounded at Minecraft's scale. */
    static String unit(double v) { return v < 1 ? String.format(java.util.Locale.ROOT, "%.2f", v) : v >= 10 ? String.format(java.util.Locale.ROOT, "%,.0f", v) : String.format(java.util.Locale.ROOT, "%.1f", v); }

    /** A 1-pixel line drawn as small steps (the GUI has no line primitive). */
    static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= n; i++) {
            int x = x0 + (n == 0 ? 0 : (x1 - x0) * i / n), y = y0 + (n == 0 ? 0 : (y1 - y0) * i / n);
            g.fill(x, y, x + 1, y + 2, color);
        }
    }

    static void rounded(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + h, color);
        g.fill(x, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
    }

    /** A paper note with a tan edge and a coloured stripe. */
    static void note(GuiGraphics g, int x, int y, int w, int h, int stripe) {
        g.fill(x + 1, y + 2, x + w + 1, y + h + 2, 0x28402818);
        rounded(g, x, y, w, h, TAN_DARK);
        rounded(g, x + 1, y + 1, w - 2, h - 2, CREAM);
        g.fill(x + 1, y + 3, x + 3, y + h - 3, stripe);
    }

    /** The rounded buttons of the Land page, used everywhere: cream with a tan edge, coral when picked or main. */
    void pill(GuiGraphics g, int x, int y, int w, int h, String label, boolean on, boolean hover) {
        g.fill(x + 1, y + 2, x + w + 1, y + h + 1, 0x20402818);
        rounded(g, x, y, w, h, on ? CORAL_DARK : TAN_DARK);
        rounded(g, x + 1, y + 1, w - 2, h - 2, on ? CORAL_DEEP : TAN);
        rounded(g, x + 1, y + 1, w - 2, h - 3, on ? (hover ? 0xFFFF9A75 : CORAL) : (hover ? 0xFFFFECE2 : CREAM));
        if (on) g.fill(x + 3, y + 2, x + w - 3, y + 3, CORAL_LIGHT);
        int tx = x + (w - font.width(label)) / 2, ty = y + (h - 8) / 2;
        if (on) g.drawString(font, label, tx + 1, ty + 1, CORAL_DARK, false);
        g.drawString(font, label, tx, ty, on ? WHITE : INK, false);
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
        folder(g, x - 8, y - 8, bw + 16, bh + 16);
        page(g, x, y, bw, bh, y + 34);
        title(g, x + 14, y + 9, asking[0]);
        int ty = y + 34;
        for (var line : body) { g.drawString(font, line, x + 14, ty, GREY, false); ty += 11; }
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
        if (label.startsWith("\u2022 ")) { // the picked one of a pair of page buttons
            label = label.substring(2); main = true;
            bw = font.width(label) + 20;
        }
        String key = label + "@" + x;
        long now = net.minecraft.Util.getMillis();
        if (hover) hoverSince.putIfAbsent(key, now); else hoverSince.remove(key);
        if (main) mainButton(g, x, y, bw, bh, hover, label);
        else plainButton(g, x, y, bw, bh, hover, label);
        if (y + bh > areaTop && y < areaBottom) hits.add(new Hit(x, Math.max(y, areaTop), x + bw, Math.min(y + bh, areaBottom), () -> run(cmd))); // also when partly scrolled out
    }

    static boolean isMain(String label) {
        for (String p : new String[] {"Buy ", "Pay ", "Donate", "Make ", "Become a Settler", "Hire", "Turn "}) if (label.startsWith(p)) return true;
        return false;
    }

    static final int LABEL = GREY, CORAL_DARK = 0xFFB9502C, CORAL_LIGHT = 0xFFFFB092;

    /** Values keep their meaning colour, darkened to read on paper, and anything plain is ink. */
    static int value(int rgb) {
        int c = rgb & 0xFFFFFF;
        if (c == 0xB8B8B9) return DIM; // sold elsewhere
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

    void mainButton(GuiGraphics g, int x, int y, int w, int h, boolean hover, String label) { pill(g, x, y, w, h, label, true, hover); }
    void plainButton(GuiGraphics g, int x, int y, int w, int h, boolean hover, String label) { pill(g, x, y, w, h, label, false, hover); }

    /** A small paper note by the mouse: first line in ink, the rest grey. */
    void tooltip(GuiGraphics g, List<String> lines, int mx, int my) {
        int tw = 0;
        for (String l : lines) tw = Math.max(tw, font.width(l));
        int th = lines.size() * 10 + 6, tx = mx + 12, ty = my - 4;
        if (tx + tw + 10 > width) tx = mx - tw - 18;
        if (ty + th + 4 > height) ty = height - th - 4;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        note(g, tx - 2, ty - 3, tw + 14, th + 6, tipColor == 0 ? CORAL : tipColor);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), tx + 7, ty + 3 + i * 10, i == 0 ? INK : GREY, false);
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
        if (command.equals(MenuPayload.CLIENT_BORDERS)) {
            ClientConfig.BORDERS.set(!ClientConfig.BORDERS.get());
            ClientConfig.SPEC.save();
            return;
        }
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
        if (asking == null) { double[] u = untilt(mx, my); mx = u[0]; my = u[1]; }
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
        if (asking == null) { double[] u = untilt(mx, my); mx = u[0]; my = u[1]; }
        if (asking == null && LandMap.mouseDragged(mx, my)) return true;
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (asking == null) { double[] u = untilt(mx, my); mx = u[0]; my = u[1]; }
        if (LandMap.mouseReleased(mx, my)) return true;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (asking == null) { double[] u = untilt(mx, my); mx = u[0]; my = u[1]; }
        if (asking != null) return true;
        if (onLand() && LandMap.mouseScrolled(mx, my, dy)) return true;
        scroll = Math.max(0, Math.min(maxScroll, scroll - dy * 22));
        return true;
    }
}

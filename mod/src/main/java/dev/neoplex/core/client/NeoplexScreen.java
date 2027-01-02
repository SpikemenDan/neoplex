package dev.neoplex.core.client;

import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.MenuPayload;
import dev.neoplex.core.net.MenuRequestPayload;
import dev.neoplex.core.rules.StockMath;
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
    static final int CREAM = 0xFFFBF6EE, TAN = 0xFFD9C7B0, TAN_DARK = 0xFFC4B096,             CORAL_MID = 0xFFF67A50, CORAL_DEEP = 0xFFD6643E, TAB_FACE = 0xFFEC9676, TAB_TEXT = 0xFF78321C, STAMP_GREEN = 0xFF2E8B4E, STAMP_RED = 0xFFC8402E;
    /** How far the open tab stands above the folder, and the buttons on its bottom edge reach below it. */
    static final int TABS_H = 25, EDGE_H = 8;
    static final ResourceLocation FOLDER_TEX = ResourceLocation.fromNamespaceAndPath("neoplexcore", "textures/gui/folder.png");

    /** How raised each tab is, 0 to 1, so switching tabs animates; and when the page last changed. */
    private final float[] lift = new float[16];
    private long lastFrame;
    /** Bounties page: sort placed bounties by name (0) or by price (1). */
    private static int bountySort;

    private int tab;
    private String page = "";
    /** The page's text boxes, in order, and what each one's button runs. */
    private final List<net.minecraft.client.gui.components.EditBox> boxes = new ArrayList<>();
    private final List<String> boxCommands = new ArrayList<>();
    private final java.util.Set<net.minecraft.client.gui.components.EditBox> amounts = new java.util.HashSet<>();
    private int boxesShown;
    /** A search box loads its page again once typing stops: what was typed last, and for how many ticks nothing changed. */
    private String lastTyped = "", searched = "";
    private int still;
    /** Enter held down answers one thing, and a click that lands just as a question opens or closes answers nothing. */
    private boolean enterHeld;
    private long quietUntil;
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
        font = MenuFont.at(1); // Minecraft's letters with smooth edges, made for the current GUI scale
        boxes.clear(); boxCommands.clear(); amounts.clear();
        seenVersion = -1; // puts the values back in the text boxes
    }

    /** The page's n-th text box, made when it's first needed. */
    private net.minecraft.client.gui.components.EditBox box(int n) {
        while (boxes.size() <= n) {
            var b = new net.minecraft.client.gui.components.EditBox(MenuFont.at(1), 0, 0, 150, 16, Component.literal("Text"));
            b.setBordered(false); // drawn as a white field with an ink outline instead
            b.setTextColor(INK);
            b.setMaxLength(160);
            b.visible = false;
            boxes.add(b);
            boxCommands.add("");
        }
        return boxes.get(n);
    }

    private net.minecraft.client.gui.components.EditBox typing() {
        for (var b : boxes) if (b.visible && b.isFocused()) return b;
        return null;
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
            int k = 0;
            for (MenuPayload.Row r : data.tabs().isEmpty() ? List.<MenuPayload.Row>of() : data.tabs().get(tab).rows())
                if (r.kind() == MenuPayload.INPUT) {
                    var b = box(k++);
                    boolean amount = r.color() == MenuPayload.AMOUNT;
                    b.setFilter(amount ? s -> s.matches("\\d{0,12}") : s -> true);
                    if (amount) amounts.add(b); else amounts.remove(b);
                    if (isSearch(r.command())) searched = r.value();
                    if (!b.isFocused()) b.setValue(r.value());
                }
        }
        if (page.equals("teamchat") && refreshIn == 0 && asking == null) refreshIn = 40; // others write too
        if (refreshIn > 0 && --refreshIn == 0) request(tab, page);
        search();
        if (onLand() && mapShown && LandMap.due()) { page = LandMap.page(); request(tab, page); }
        if (ClientStatus.current == null) onClose(); // left the server, or the rules went off
    }

    /** A box that filters the list under it as you type; other boxes that open a page wait for their button. */
    private static boolean isSearch(String command) { return command.startsWith(MenuPayload.PAGE) && command.endsWith("?{}"); }

    private void search() {
        var b = typing();
        if (b == null || !isSearch(boxCommands.get(boxes.indexOf(b)))) return;
        String now = b.getValue().trim();
        if (!now.equals(lastTyped)) { lastTyped = now; still = 0; }
        else if (++still == 8 && !now.equals(searched)) { searched = now; run(boxCommands.get(boxes.indexOf(b)).replace("{}", now)); }
    }

    private static boolean isEnter(int key) { return key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER; }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (isEnter(key)) enterHeld = false;
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (isEnter(key)) {
            if (enterHeld) return true;
            enterHeld = true;
        }
        if (asking != null) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { asking = null; return true; }
            if (isEnter(key)) { String c = asking[3]; asking = null; send(c); return true; }
            return true;
        }
        var input = typing();
        if (input != null) {
            if (isEnter(key)) { submitInput(boxes.indexOf(input)); return true; }
            if (key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return input.keyPressed(key, scan, mods);
            input.setFocused(false);
            return true;
        }
        if (StatusDisplay.MENU.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    /** Whether the land map was on the page just drawn. The Land tab's other pages (Outskirts, Your Team) have none, and their buttons need the clicks. */
    private boolean mapShown;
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
        edgeAction = null; backRow = null; choices.clear();
        showSort = false;
        // one folder size for every page, in the middle of the screen (tabs and bottom edge included), so nothing moves between pages
        int w = Math.min(520, width - 64), left = (width - w) / 2;
        int fw = w + 52, fh = Math.min(380, height - TABS_H - EDGE_H - 12), fx = left - 26, fy = (height - TABS_H - fh - EDGE_H) / 2 + TABS_H; // the folder
        int px = fx + 12, py = fy + 12, pw = fw - 24, ph = fh - 24; // the page in it
        int top = py + 22, panelBottom = py + ph;
        boolean tight = onLand() && fh < 245 && data.tabs().get(tab).rows().stream().anyMatch(x -> x.kind() == MenuPayload.MAP); // small windows: no title above the map, so it stays usable
        int mx = mx0, my = my0;

        g.pose().pushPose();
        if (data == null || data.tabs().isEmpty()) {
            folder(g, fx, fy, fw, fh);
            page(g, px, py, pw, ph);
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
        int full = 0;
        for (int i = 0; i < n; i++) full += font.width(data.tabs().get(i).title()) + 35;
        tabsIconOnly = full > fw - 28; // small windows: the closed tabs show only their icons
        int all = -3;
        for (int i = 0; i < n; i++) all += (tws[i] = tabsIconOnly && i != tab ? 26 : font.width(data.tabs().get(i).title()) + 32) + 3;
        int tx = fx + (fw - all) / 2; // in the middle of the folder's edge
        for (int i = 0; i < n; i++) {
            tx0[i] = tx; tx += tws[i] + 3;
            lift[i] += ((i == tab ? 1f : 0f) - lift[i]) * dt;
        }
        shadow(g, fx, fy, fw, fh);
        for (int i = 0; i < n; i++) drawTab(g, i, tx0[i], tws[i], fy, mx, my);
        folder(g, fx, fy, fw, fh);
        for (int i = 0; i < n; i++) if (lift[i] > 0.02f) g.fill(tx0[i] + 1, fy - 1, tx0[i] + tws[i] - 1, fy + 3, CORAL);

        int areaTop = tight ? py + 10 : top + 14, areaBottom = panelBottom - 12;
        page(g, px, py, pw, ph);
        boolean showReply = reply != null && now - replyAt < 10000;
        if (shownRows != data.tabs().get(tab).rows()) { // written out once, not every frame: a market's list is long
            shownRows = data.tabs().get(tab).rows();
            titledRows.clear();
            for (MenuPayload.Row r0 : shownRows)
                titledRows.add(r0.kind() == MenuPayload.NOTE || r0.kind() == MenuPayload.MAP || r0.kind() == MenuPayload.INPUT || r0.kind() == MenuPayload.SWATCH || r0.kind() == MenuPayload.BAR || r0.kind() == MenuPayload.CHART || r0.kind() == MenuPayload.VINTAGES ? r0 : r0.titled());
        }
        List<MenuPayload.Row> rows = new ArrayList<>(titledRows);
        if (data.tabs().get(tab).title().equals("Bounties") && page.isEmpty()) {
            sortBounties(rows);
            showSort = rows.stream().filter(x -> x.kind() == MenuPayload.ROW && x.icon().equals("minecraft:skeleton_skull")).count() > 1;
        }
        takeSpots(rows, tight);
        takeTitle(rows, data.tabs().get(tab).title());

        // the rest goes in boxes, one for each section
        g.enableScissor(left - 4, areaTop - 2, left + w + 4, areaBottom);
        int y = areaTop - (int) scroll, contentStart = y, mapEnd = Integer.MIN_VALUE;
        view = new View(left, w, mx, my, areaTop, areaBottom);
        List<Box> all2 = boxes(rows);
        int beside = besideLog(all2), sideH = beside < 0 ? 0 : fitLog(all2, beside, w, areaBottom - areaTop);
        boxesShown = 0;
        for (var b : boxes) b.visible = false;
        for (int i = 0; i < all2.size(); i++) {
            Box b = all2.get(i);
            if (b.map != null) {
                LandMap.above = y - contentStart;
                y += LandMap.render(g, font, left, y, w, mx, my, b.map.value(), b.map.label(), areaTop, areaBottom);
                mapEnd = y;
                y = tiles(g, b.rows, y);
            } else if (i == beside) { // the small boxes on the left, the money log on the right
                int hw = (w - GAP) / 2, sy = y;
                draw(g, all2.get(all2.size() - 1), left + w - hw, hw, y, sideH);
                for (; i < all2.size() - 1; i++) {
                    int h = i == all2.size() - 2 ? y + sideH - sy : height(all2.get(i), hw);
                    draw(g, all2.get(i), left, hw, sy, h);
                    sy += h + GAP;
                }
                y += sideH + GAP;
            } else if (b.half && i + 1 < all2.size() && all2.get(i + 1).half) { // two small boxes share a line
                Box b2 = all2.get(++i);
                int hw = (w - GAP) / 2, h = Math.max(height(b, hw), height(b2, hw));
                draw(g, b, left, hw, y, h);
                draw(g, b2, left + w - hw, hw, y, h);
                y += h + GAP;
            } else {
                int h = height(b, w);
                draw(g, b, left, w, y, h);
                y += h + GAP;
            }
        }
        g.disableScissor();
        for (var b : boxes) if (!b.visible && b.isFocused()) b.setFocused(false);
        int contentH = y - contentStart;
        mapShown = mapEnd != Integer.MIN_VALUE;
        if (mapEnd != Integer.MIN_VALUE) LandMap.reserve = y - mapEnd; // what comes after the map (notes, Buy) must fit under it
        maxScroll = Math.max(0, contentH - GAP - (areaBottom - areaTop));
        if (scroll > maxScroll) scroll = maxScroll;
        if (maxScroll > 0) { // there's more below: a thin bar on the page's edge
            int bh = areaBottom - areaTop, th = Math.max(16, bh * bh / (bh + maxScroll)), ty = areaTop + (int) ((bh - th) * scroll / maxScroll);
            g.fill(left + w + 6, areaTop, left + w + 8, areaBottom, 0xFFEDE3D4);
            g.fill(left + w + 6, ty, left + w + 8, ty + th, TAN_DARK);
        }

        if (showSort) { // Sort By Name | Price, on the title's line
            int bx = left + w;
            String[] names = {"Price", "Name"};
            for (int k = 0; k < 2; k++) {
                int sortKey = k == 0 ? 1 : 0;
                int bw = font.width(names[k]) + 14;
                bx -= bw;
                boolean hv = mx >= bx && mx <= bx + bw && my >= top - 12 && my <= top + 4;
                pill(g, bx, top - 12, bw, 16, names[k], bountySort == sortKey, hv);
                hits.add(new Hit(bx, top - 12, bx + bw, top + 4, () -> bountySort = sortKey));
                bx -= 4;
            }
            smallText(g, "Sort By", bx - 2 - Math.round(font.width("Sort By") * 0.75f), top - 7, GREY);
        }
        int cx = showSort ? left + w - 130 : left + w; // what the page shows (which market, borders on or off), always on the title's line
        for (MenuPayload.Row a : choices) {
            boolean on = a.label().startsWith("\u2022 ") || a.command().equals(MenuPayload.CLIENT_BORDERS) && ClientConfig.BORDERS.get();
            String label = buttonLabel(a).replace("\u2022 ", "");
            int bw = font.width(label) + 14, bx = cx - bw;
            pill(g, bx, top - 12, bw, 16, label, on, mx >= bx && mx <= cx && my >= top - 12 && my <= top + 4);
            hits.add(new Hit(bx, top - 12, cx, top + 4, () -> run(a.command())));
            cx = bx - 4;
        }
        if (data.tabs().get(tab).title().equals("Status") && backRow == null) cx = cornerPicker(g, cx, top - 12, mx, my);
        if (!tight) title(g, left, top - 13, cx - left - 8);
        // the folder's bottom edge: Back on the left, the page's main button on the right
        int ey = fy + fh - 10, edgeEnd = fx + 18;
        if (backRow != null) edgeEnd += edgeButton(g, "\u2039 " + backRow.label(), backRow.command(), edgeEnd, false, ey, fw, mx, my) + 6;
        if (edgeAction != null) edgeButton(g, edgeAction.label(), edgeAction.command(), fx + fw - 18, true, ey, fx + fw - 24 - edgeEnd, mx, my);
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

    /** The corner display's size and place: two sizes, and a small screen with four corners to click. Only on your own game. Where the title line's free part ends now. */
    private int cornerPicker(GuiGraphics g, int right, int y, int mx, int my) {
        int w = 30, h = 16, x = right - w;
        rounded(g, x, y, w, h, TAN_DARK);
        rounded(g, x + 1, y + 1, w - 2, h - 2, WHITE);
        ClientConfig.Corner now = ClientConfig.CORNER.get();
        for (ClientConfig.Corner c : ClientConfig.Corner.values()) {
            boolean l = c.name().endsWith("LEFT"), t = c.name().startsWith("TOP");
            int hx = l ? x : x + w / 2, hy = t ? y : y + h / 2, cx = l ? x + 2 : x + w - 12, cy = t ? y + 2 : y + h - 7;
            boolean over = mx >= hx && mx < hx + w / 2 && my >= hy && my < hy + h / 2;
            g.fill(cx, cy, cx + 10, cy + 5, c == now && StatusDisplay.shown() ? CORAL : over ? TAN_DARK : TAN);
            if (over) tip = List.of(MenuPayload.tc(c.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ')));
            hits.add(new Hit(hx, hy, hx + w / 2 - 1, hy + h / 2 - 1, () -> showDisplay(ClientConfig.CORNER, c)));
        }
        x -= 2;
        for (ClientConfig.Size size : new ClientConfig.Size[] {ClientConfig.Size.BIG, ClientConfig.Size.COMPACT}) {
            String label = MenuPayload.tc(size.name().toLowerCase(java.util.Locale.ROOT));
            int bw = font.width(label) + 14, bx = x - 4 - bw;
            pill(g, bx, y, bw, h, label, size == ClientConfig.SIZE.get() && StatusDisplay.shown(), mx >= bx && mx < bx + bw && my >= y && my < y + h);
            hits.add(new Hit(bx, y, bx + bw - 1, y + h - 1, () -> showDisplay(ClientConfig.SIZE, size)));
            x = bx;
        }
        int tw = Math.round(font.width("Corner Display") * 0.75f);
        smallText(g, "Corner Display", x - 6 - tw, y + 5, GREY);
        return x - 6 - tw;
    }

    private static <T extends Enum<T>> void showDisplay(net.neoforged.neoforge.common.ModConfigSpec.EnumValue<T> setting, T value) {
        setting.set(value);
        ClientConfig.MODE.set(ClientConfig.Mode.COMPACT); // also brings it back if it was hidden
        ClientConfig.SPEC.save();
    }

    /** What the title line says: the page's name, and a few small words after it. */
    private String pageTitle = "", pageInfo = "";
    static NeoplexScreen current;

    @Override
    public void removed() {
        if (current == this) current = null;
        super.removed();
    }
    /** Every page has the same spots: Back at the folder's bottom left, the main button at its bottom right, choices on the title's line. */
    private MenuPayload.Row edgeAction, backRow;
    private final List<MenuPayload.Row> choices = new ArrayList<>();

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
    private List<MenuPayload.Row> shownRows;
    private final List<MenuPayload.Row> titledRows = new ArrayList<>();

    /** The title line names the page you're on: the open page's own heading, or the tab's name. */
    private void takeTitle(List<MenuPayload.Row> rows, String tabName) {
        pageTitle = tabName; pageInfo = "";
        for (MenuPayload.Row r : rows)
            if (r.kind() == MenuPayload.HEADING && (backRow != null || r.label().equalsIgnoreCase(tabName))) { pageTitle = r.label(); pageInfo = r.value(); rows.remove(r); return; }
        if (backRow != null && !rows.isEmpty() && rows.get(0).kind() == MenuPayload.SECTION && !rows.get(0).label().isEmpty()) pageTitle = rows.remove(0).label();
    }

    // ---- Boxes: every section of a page is a box with its name on top, so each group stands apart from the next ----

    static final int GAP = 7, PAD = 9, HEAD = 17, ROW_H = 20, NOTE_H = 10;
    private record View(int left, int w, int mx, int my, int top, int bottom) {
        boolean over(int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h && my >= top && my < bottom; }
    }
    private View view;

    private static final class Box {
        String title = "", info = "";
        int infoColor;
        boolean half;
        MenuPayload.Row map, you, action; // the land map; your name and photo; the button beside the title
        final List<MenuPayload.Row> rows = new ArrayList<>();
        List<String[]> slots; // a market's goods, laid out like the inside of a chest: item, price
        int cell = SLOT; // how wide a slot is: wider when its stock is written beside it
        String open = ""; // the page a slot opens, its item's id after it
        boolean empty() { return title.isEmpty() && rows.isEmpty() && map == null && you == null && slots == null; }
    }

    /** A new box starts at every section (or heading). A button named after its section ("Mark Intake" in Intake) goes beside the title. */
    private List<Box> boxes(List<MenuPayload.Row> rows) {
        List<Box> out = new ArrayList<>();
        Box b = new Box();
        for (MenuPayload.Row r : rows) {
            if (r.kind() == MenuPayload.SECTION || r.kind() == MenuPayload.HEADING) {
                if (b.map != null) continue; // under the map there's no room for headings, and the main button says it all
                if (!b.empty()) out.add(b);
                b = new Box();
                if (tab == 0 && r.kind() == MenuPayload.HEADING) { b.you = r; continue; }
                b.title = r.label();
                b.half = r.kind() == MenuPayload.SECTION && r.color() == MenuPayload.HALF;
                if (r.kind() == MenuPayload.HEADING) { b.info = r.value(); b.infoColor = r.color(); }
            } else if (r.kind() == MenuPayload.MAP) {
                if (!b.empty()) out.add(b);
                b = new Box();
                b.map = r;
            } else if (r.kind() == MenuPayload.LINK && r.icon().startsWith(MenuPayload.SLOTS)) {
                if (!b.empty()) out.add(b);
                b = new Box();
                b.title = r.label();
                b.slots = slotCache.computeIfAbsent(r.icon(), k -> java.util.Arrays.stream(k.substring(MenuPayload.SLOTS.length()).split(";")).map(x -> x.split("=", 2)).filter(x -> x.length == 2).toList());
                b.open = r.command().replaceFirst("^" + MenuPayload.PAGE + "t:(\\w+):.*", MenuPayload.PAGE + "i:$1:");
                if (!b.slots.isEmpty() && stockOf(b.slots.get(0)[1]) != null) b.cell = STOCK_W;
                b.half = b.slots.size() <= perLine((view.w - GAP) / 2, b.cell);
                out.add(b);
                b = new Box();
            } else if (r.kind() == MenuPayload.BUTTON && b.action == null && !b.title.isEmpty() && verb(r.label(), b.title) != null) b.action = r;
            else b.rows.add(r);
        }
        if (!b.empty()) out.add(b);
        return out;
    }

    /** Where the small boxes beside the Status page's money log start; -1 on every other page. */
    private int besideLog(List<Box> all) {
        int i = all.size() - 1;
        if (tab != 0 || backRow != null || i < 1 || !all.get(i).half || !all.get(i).title.equals(MenuPayload.LOG)) return -1;
        while (i > 0 && all.get(i - 1).half) i--;
        return i < all.size() - 1 ? i : -1;
    }

    /** Keeps as many of the log's newest lines as fit without scrolling, 3 at least under the debt total and the link to all of them. The height both sides get. */
    private int fitLog(List<Box> all, int from, int w, int room) {
        int hw = (w - GAP) / 2, stack = -GAP;
        Box log = all.get(all.size() - 1);
        for (int i = 0; i < all.size() - 1; i++) {
            if (i < from) room -= GAP + height(all.get(i), w);
            else stack += GAP + height(all.get(i), hw);
        }
        while (log.rows.size() > 5 && height(log, hw) > Math.max(room, stack)) log.rows.remove(log.rows.size() - 1);
        return Math.max(stack, height(log, hw));
    }

    private static final int SLOT = 18, STOCK_W = 62;
    private final Map<String, List<String[]>> slotCache = new java.util.HashMap<>();
    /** "5/320" on a slot: what's in stock and what's normal. Null for a price. */
    private static long[] stockOf(String s) {
        int i = s.indexOf('/');
        if (i < 1 || i == s.length() - 1 || i != s.lastIndexOf('/') || s.length() > 37 || !s.chars().allMatch(c -> c == '/' || c >= '0' && c <= '9')) return null;
        return new long[] {Long.parseLong(s.substring(0, i)), Long.parseLong(s.substring(i + 1))};
    }
    private static int perLine(int w, int cell) { return Math.max(1, (w - 2 * PAD) / cell); }
    /** "850", "6,554", "16k". */
    private static String brief(long n) { return n < 10_000 ? String.format(java.util.Locale.ROOT, "%,d", n) : Math.round(n / 1000.0) + "k"; }

    /** "Mark" for "Mark Intake" beside Intake, "Remove" for "Remove Leo" beside Leo; null when the button is about something else. */
    private static String verb(String button, String name) {
        int i = button.indexOf(' ');
        if (i < 0 || name.isEmpty()) return null;
        String about = button.substring(i + 1), n = name.split(" \u00b7 ")[0];
        return about.startsWith(n) || n.startsWith(about) ? button.substring(0, i) : null;
    }

    private List<FormattedCharSequence> noteLines(String text, int w) { return MenuFont.at(0.75f).split(Component.literal(text), Math.round(w / 0.75f)); }

    /** How tall a box is. Kept in step with {@link #draw}. */
    private int height(Box b, int w) {
        if (b.you != null) return 58;
        if (b.slots != null) return HEAD + 10 + (b.slots.size() + perLine(w, b.cell) - 1) / perLine(w, b.cell) * SLOT;
        int iw = w - 2 * PAD, y = b.title.isEmpty() ? 4 : HEAD + 5;
        for (int i = 0; i < b.rows.size(); i++) {
            MenuPayload.Row r = b.rows.get(i);
            switch (r.kind()) {
                case MenuPayload.NOTE -> y += noteLines(r.label(), iw).size() * NOTE_H + 5;
                case MenuPayload.CHART -> y += 84;
                case MenuPayload.VINTAGES -> y += 28;
                case MenuPayload.BUTTON, MenuPayload.ACTION -> {
                    int x = 0;
                    for (; i < b.rows.size() && isButton(b.rows.get(i)); i++) {
                        int bw = buttonWidth(b.rows.get(i));
                        if (x > 0 && b.rows.get(i).icon().equals(MenuPayload.APART)) x += LINE_GAP;
                        if (x > 0 && x + bw > iw) { x = 0; y += 22; }
                        x += bw + 6;
                    }
                    i--;
                    y += 24;
                }
                case MenuPayload.ROW -> { while (i + 1 < b.rows.size() && b.rows.get(i + 1).kind() == MenuPayload.BUTTON && verb(b.rows.get(i + 1).label(), r.label()) != null) i++; y += ROW_H; }
                default -> y += r.kind() == MenuPayload.LINK || r.kind() == MenuPayload.INPUT ? ROW_H : 24;
            }
        }
        return y + 4;
    }

    private static final int LINE_GAP = 6;

    /** As it's drawn: the mark of a picked button isn't part of its words. */
    private int buttonWidth(MenuPayload.Row r) { return font.width(buttonLabel(r).replace("\u2022 ", "")) + 20; }

    private static boolean isButton(MenuPayload.Row r) { return r.kind() == MenuPayload.BUTTON || r.kind() == MenuPayload.ACTION; }

    private void draw(GuiGraphics g, Box b, int x, int w, int y0, int h) {
        View v = view;
        if (b.you != null) { you(g, b, x, w, y0); return; }
        if (y0 > v.bottom || y0 + h < v.top) { for (MenuPayload.Row r : b.rows) if (r.kind() == MenuPayload.INPUT) boxesShown++; return; }
        card(g, x, y0, w, h);
        int left = x + PAD, iw = w - 2 * PAD, right = left + iw, y = y0 + 4;
        if (!b.title.isEmpty()) {
            g.fill(x + 1, y0 + 2, x + w - 1, y0 + HEAD, CARD_HEAD); g.fill(x + 2, y0 + 1, x + w - 2, y0 + 2, CARD_HEAD);
            g.fill(x + 1, y0 + HEAD, x + w - 1, y0 + HEAD + 1, CARD_EDGE);
            g.drawString(font, b.title, left, y0 + 5, CORAL_TEXT, false);
            if (b.action != null) {
                String label = verb(b.action.label(), b.title);
                int bw = font.width(label) + 16;
                drawButton(g, label, b.action.command(), x + w - 3 - bw, y0 + 2, bw, 14, v.mx, v.my, v.top, v.bottom);
            } else if (!b.info.isEmpty()) {
                String info = dev.neoplex.core.rules.PlexSign.in(b.info);
                g.drawString(font, info, right - font.width(info), y0 + 5, value(b.infoColor), false);
            }
            y = y0 + HEAD + 5;
        }
        if (b.slots != null) for (int i = 0, n = perLine(w, b.cell); i < (b.cell == SLOT ? (b.slots.size() + n - 1) / n * n : b.slots.size()); i++) { // full lines, like a chest's, empty slots at the end
            int sx = left + (iw - n * b.cell) / 2 + i % n * b.cell, sy = y + i / n * SLOT;
            if (sy > v.bottom || sy + SLOT < v.top) continue;
            g.fill(sx, sy, sx + SLOT, sy + SLOT, TAN);
            g.fill(sx + 1, sy + 1, sx + SLOT, sy + SLOT, WHITE);
            g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, SLOT_FILL);
            if (i >= b.slots.size()) continue;
            String[] s = b.slots.get(i);
            var sk = dev.neoplex.core.rules.MarketGroups.decodeSlotKey(s[0]);
            int idx = dev.neoplex.core.rules.MarketGroups.cycleIndex(net.minecraft.Util.getMillis(), sk.members().size());
            String shownId = sk.members().isEmpty() ? s[0] : sk.members().get(idx);
            ItemStack it = icon(shownId);
            long[] low = stockOf(s[1]);
            g.renderItem(it, sx + 1, sy + 1);
            if (v.over(sx, sy, b.cell, SLOT)) {
                g.pose().pushPose(); g.pose().translate(0, 0, 200);
                g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0x80FFFFFF);
                g.pose().popPose();
                String title = sk.isGroup() ? sk.groupName() : it.getHoverName().getString();
                List<String> lines = new ArrayList<>();
                lines.add(title);
                if (low == null) lines.add(dev.neoplex.core.rules.PlexSign.in(s[1]));
                else {
                    lines.add("In Stock: " + StockMath.amount(low[0], it.getMaxStackSize()));
                    lines.add("Normal: " + StockMath.amount(low[1], it.getMaxStackSize()));
                }
                if (sk.isGroup()) lines.add("Variant (" + (idx + 1) + "/" + sk.members().size() + "): " + it.getHoverName().getString());
                tip = lines;
            }
            int of = s[1].indexOf(" for "); // "64 for 16 Plex": 64 trade at once, shown like a stack's count
            if (of > 0) LecternScreen.count(g, s[1].substring(0, of), sx + 1, sy + 1);
            else if (low != null) smallText(g, brief(low[0]) + "/" + brief(low[1]), sx + SLOT + 2, sy + 6, value(low[0] == 0 ? 0xFF6B5E : 0xFF8559));
            hit(sx, sy, b.cell, SLOT, b.open + sk.canonical());
        }
        for (int i = 0; i < b.rows.size(); i++) {
            MenuPayload.Row r = b.rows.get(i);
            switch (r.kind()) {
                case MenuPayload.ROW -> {
                    int lx = left, end = right;
                    ItemStack ic = icon(r.icon());
                    boolean faded = r.color() == 0xB8B8B9 && !ic.isEmpty(); // an item sold elsewhere: greyed out, says where on hover
                    if (!ic.isEmpty()) { g.renderItem(ic, left, y + 1); lx += 22; }
                    if (faded) {
                        g.pose().pushPose(); g.pose().translate(0, 0, 200);
                        g.fill(left, y + 1, left + 16, y + 17, 0xB0FFFDF9);
                        g.pose().popPose();
                        if (v.over(left, y, iw, ROW_H)) tip = List.of(r.label(), r.value());
                    }
                    while (i + 1 < b.rows.size() && b.rows.get(i + 1).kind() == MenuPayload.BUTTON && verb(b.rows.get(i + 1).label(), r.label()) != null) { // the row's own buttons, at its end
                        MenuPayload.Row a = b.rows.get(++i);
                        String label = verb(a.label(), r.label());
                        int bw = font.width(label) + 14;
                        end -= bw;
                        drawButton(g, label, a.command(), end, y + 2, bw, 15, v.mx, v.my, v.top, v.bottom);
                        end -= 6;
                    }
                    g.drawString(font, r.label(), lx, y + 6, GREY, false);
                    String rv = r.label().equals("Bank") || r.label().equals("Purse") ? dev.neoplex.core.rules.PlexSign.balance(r.value()) : dev.neoplex.core.rules.PlexSign.in(r.value());
                    String t = fit(rv, end - lx - font.width(r.label()) - 10);
                    g.drawString(font, t, end - font.width(t), y + 6, value(r.color()), false);
                    y += ROW_H;
                }
                case MenuPayload.LINK -> {
                    if (y > v.bottom || y + ROW_H < v.top) { y += ROW_H; continue; }
                    boolean hover = v.over(x + 3, y, w - 6, ROW_H);
                    if (hover) rounded(g, x + 3, y, w - 6, ROW_H - 1, CARD_HOVER);
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    if (!ic.isEmpty()) { g.renderItem(ic, left, y + 1); lx += 22; }
                    g.drawString(font, r.label(), lx, y + 6, hover ? CORAL_TEXT : INK, false);
                    g.drawString(font, "\u203a", right - font.width("\u203a"), y + 6, hover ? CORAL_TEXT : DIM, false);
                    String t = fit(dev.neoplex.core.rules.PlexSign.in(r.value()), right - 10 - lx - font.width(r.label()) - 10);
                    g.drawString(font, t, right - 10 - font.width(t), y + 6, value(r.color()), false);
                    hit(x + 3, y, w - 6, ROW_H, r.command());
                    y += ROW_H;
                }
                case MenuPayload.BUTTON, MenuPayload.ACTION -> { // buttons that follow each other share a line
                    int bx = left;
                    for (; i < b.rows.size() && isButton(b.rows.get(i)); i++) {
                        String label = buttonLabel(b.rows.get(i));
                        int bw = buttonWidth(b.rows.get(i));
                        boolean apart = bx > left && b.rows.get(i).icon().equals(MenuPayload.APART);
                        if (apart) bx += LINE_GAP;
                        if (bx > left && bx + bw > right) { bx = left; y += 22; }
                        else if (apart) g.fill(bx - 7, y + 3, bx - 6, y + 19, GREY); // halfway between the two buttons
                        drawButton(g, label, b.rows.get(i).command(), bx, y + 2, bw, 18, v.mx, v.my, v.top, v.bottom);
                        bx += bw + 6;
                    }
                    i--;
                    y += 24;
                }
                case MenuPayload.NOTE -> { // explanations: smaller and grey
                    for (FormattedCharSequence line : noteLines(r.label(), iw)) { smallText(g, line, left, y + 3, r.color() == 0 ? GREY : INK); y += NOTE_H; }
                    y += 5;
                }
                case MenuPayload.INPUT -> {
                    int n = boxesShown++;
                    var input = box(n);
                    boxCommands.set(n, r.command());
                    g.drawString(font, r.label(), left, y + 6, GREY, false);
                    String saveLabel = r.icon().isEmpty() ? "Save" : r.icon(); // an input row's icon field names its button
                    int bw = font.width(saveLabel) + 20, fw = Math.min(r.color() == MenuPayload.AMOUNT ? 80 : 180, iw - font.width(r.label()) - bw - 16), ix = right - bw - 6 - fw;
                    input.setX(ix + 5); input.setY(y + 6); input.setWidth(fw - 10);
                    input.visible = y >= v.top && y + ROW_H <= v.bottom;
                    if (input.visible) {
                        rounded(g, ix, y + 1, fw, 17, input.isFocused() ? CORAL : TAN_DARK);
                        rounded(g, ix + 1, y + 2, fw - 2, 15, WHITE);
                        if (input.isFocused()) typing(g, input, ix + 5, y + 6, fw - 10);
                        else g.drawString(font, font.plainSubstrByWidth(input.getValue(), fw - 10), ix + 5, y + 6, INK, false);
                    }
                    drawButton(g, saveLabel, "\u0000input" + n, right - bw, y + 1, bw, 17, v.mx, v.my, v.top, v.bottom);
                    y += ROW_H;
                }
                case MenuPayload.SWATCH -> { swatches(g, r, left, y + 2); y += 24; }
                case MenuPayload.BAR -> { bar(g, r, left, iw, y); y += 24; }
                case MenuPayload.CHART -> { chart(g, r, left, iw, y); y += 84; }
                case MenuPayload.VINTAGES -> {
                    if (what(g, right - 12, y0 + 2, v.mx, v.over(right - 12, y0 + 2, 12, 12) ? v.my : -1)) tip = List.of(r.label().split("\n"));
                    String[] f = r.value().split(",");
                    int[] vintages = new int[f.length];
                    long[] pays = new long[f.length];
                    for (int k = 0; k < f.length; k++) { String[] p = f[k].split("="); vintages[k] = Integer.parseInt(p[0]); pays[k] = Long.parseLong(p[1]); }
                    vintages(g, vintages, pays, left, y + 1, iw);
                    y += 28;
                }
                default -> y += 24;
            }
        }
    }

    /** The text box being typed in: the game draws its own with a shadow, which smudges ink on paper. */
    private void typing(GuiGraphics g, net.minecraft.client.gui.components.EditBox b, int x, int y, int w) {
        String t = b.getValue(), marked = b.getHighlighted();
        int at = b.getCursorPosition(), from = 0;
        while (font.width(t.substring(from, at)) > w - 2) from++;
        if (!marked.isEmpty()) {
            int m = at >= marked.length() && t.startsWith(marked, at - marked.length()) ? at - marked.length() : at;
            int x0 = x + font.width(t.substring(from, Math.max(from, m))), x1 = x + font.width(t.substring(from, Math.max(from, m + marked.length())));
            g.fill(x0 - 1, y - 2, Math.min(x + w, x1 + 1), y + 10, 0x60FF8559);
        }
        g.drawString(font, font.plainSubstrByWidth(t.substring(from), w), x, y, INK, false);
        if (net.minecraft.Util.getMillis() / 500 % 2 == 0) g.fill(x + font.width(t.substring(from, at)), y - 1, x + font.width(t.substring(from, at)) + 1, y + 9, INK);
    }

    /** What's under the land map: a line of small notes, then the ways on from here as tiles side by side. */
    private int tiles(GuiGraphics g, List<MenuPayload.Row> rows, int y) {
        View v = view;
        List<MenuPayload.Row> tiles = new ArrayList<>();
        for (MenuPayload.Row r : rows) {
            if (r.kind() == MenuPayload.LINK || isButton(r)) { tiles.add(r); continue; }
            String text = r.kind() == MenuPayload.NOTE ? r.label() : r.label() + ": " + r.value();
            if (r.kind() == MenuPayload.NOTE && LandMap.compact(v.top, v.bottom) && text.startsWith("Click")) continue; // the how-to, where there's no room
            for (FormattedCharSequence line : noteLines(text, v.w)) { smallText(g, line, v.left, y + 2, GREY); y += NOTE_H; }
            y += 2;
        }
        for (int i = 0; i < tiles.size(); i += 3) {
            int n = Math.min(3, tiles.size() - i), tw = (v.w - GAP * (n - 1)) / n;
            for (int k = 0; k < n; k++) {
                MenuPayload.Row r = tiles.get(i + k);
                int x = v.left + k * (tw + GAP);
                boolean hover = v.over(x, y, tw, ROW_H);
                card(g, x, y, tw, ROW_H);
                if (hover) rounded(g, x + 1, y + 1, tw - 2, ROW_H - 2, CARD_HOVER);
                int lx = x + 7;
                ItemStack ic = icon(r.icon());
                if (!ic.isEmpty()) { g.renderItem(ic, x + 5, y + 2); lx = x + 25; }
                String label = fit(buttonLabel(r), tw - (lx - x) - 16);
                g.drawString(font, label, lx, y + 6, hover ? CORAL_TEXT : INK, false);
                String t = fit(r.value(), x + tw - 16 - lx - font.width(label) - 8);
                if (r.kind() == MenuPayload.LINK) {
                    g.drawString(font, "\u203a", x + tw - 10, y + 6, DIM, false);
                    g.drawString(font, t, x + tw - 15 - font.width(t), y + 6, value(r.color()), false);
                }
                hit(x, y, tw, ROW_H, r.command());
            }
            y += ROW_H + GAP;
        }
        return y;
    }

    /** You: a taped photo, your name, your status stamped beside it. */
    private void you(GuiGraphics g, Box b, int x, int w, int y) {
        View v = view;
        int cy = y + 27, nx = x + 58; // middle of the photo; where the name starts
        photo(g, x + 2, cy - 22);
        List<MenuPayload.Row> acts = b.rows.stream().filter(NeoplexScreen::isButton).toList();
        Component nm = Component.literal(b.you.label().toUpperCase(java.util.Locale.ROOT)).withStyle(s -> s.withFont(BUNGEE));
        g.pose().pushPose();
        g.pose().translate(nx, cy - (acts.isEmpty() ? 6 : 15), 0);
        g.pose().scale(1.5f, 1.5f, 1f);
        g.drawString(MenuFont.at(1.5f), nm, 0, 0, INK, false);
        g.pose().popPose();
        if (!b.you.value().isEmpty()) stamp(g, b.you.value(), value(b.you.color()) == INK ? GREY : value(b.you.color()), x + w, cy, v.mx, v.my);
        int ex = nx; // anything but the main button under the name
        for (MenuPayload.Row a : acts) {
            int bw = font.width(a.label()) + 20;
            drawButton(g, a.label(), a.command(), ex, cy + 5, bw, 16, v.mx, v.my, v.top, v.bottom);
            ex += bw + 6;
        }
    }

    private String fit(String t, int w) {
        if (font.width(t) <= w) return t;
        return w <= 12 ? "" : font.plainSubstrByWidth(t, w - 6) + "\u2026";
    }

    /** A clickable part of the page, also when it's partly scrolled out. */
    private void hit(int x, int y, int w, int h, String cmd) {
        if (!cmd.isEmpty() && y + h > view.top && y < view.bottom) hits.add(new Hit(x, Math.max(y, view.top), x + w, Math.min(y + h, view.bottom), () -> run(cmd)));
    }

    static final int SLOT_FILL = 0xFFEBE0CF, CARD = 0xFFFFFDF9, CARD_EDGE = 0xFFE3D6C3, CARD_HEAD = 0xFFFBEFE3, CARD_HOVER = 0xFFFFEFE6;
    private static void card(GuiGraphics g, int x, int y, int w, int h) {
        rounded(g, x, y, w, h, CARD_EDGE);
        rounded(g, x + 1, y + 1, w - 2, h - 2, CARD);
    }

    /** Colour choices. */
    private void swatches(GuiGraphics g, MenuPayload.Row r, int sx, int y) {
        String[] names = r.label().split("\\|"), hex = r.value().split(",");
        for (int k = 0; k < hex.length && k < names.length; k++) {
            int col;
            try { col = 0xFF000000 | Integer.parseInt(hex[k], 16); } catch (NumberFormatException e) { continue; }
            boolean picked = k == r.color();
            if (picked) rounded(g, sx - 2, y - 2, 20, 20, CORAL);
            rounded(g, sx, y, 16, 16, col);
            if (view.over(sx, y, 16, 16)) tip = List.of(names[k], picked ? "Your Color" : "Click to Use");
            if (!picked) hit(sx, y, 16, 16, r.command().replace("{}", names[k]));
            sx += 22;
        }
    }

    /** Stock against a normal amount: coral when short, green around normal. */
    private void bar(GuiGraphics g, MenuPayload.Row r, int bx, int bw, int y) {
        long have = 0, normal = 1;
        try { String[] f = r.value().split("/"); have = Long.parseLong(f[0]); normal = Math.max(1, Long.parseLong(f[1])); } catch (Exception ignored) {}
        int by = y + 3;
        rounded(g, bx, by, bw, 8, TAN);
        rounded(g, bx + 1, by + 1, bw - 2, 6, CREAM);
        float f = Math.min(1f, have / (2f * normal)); // the middle of the bar is "normal"
        int fill = Math.round((bw - 2) * f);
        if (fill > 0) g.fill(bx + 1, by + 1, bx + 1 + fill, by + 7, f < 0.25f ? CORAL : f < 0.75f ? 0xFF7ED69B : 0xFF5BAE76);
        g.fill(bx + bw / 2, by - 2, bx + bw / 2 + 1, by + 10, DIM);
        smallText(g, "Normal", bx + bw / 2 - 12, by + 12, DIM);
    }

    /** What each Vintage sells for: a line of small boxes, the Vintage over its price. From the last one on, the price stays. */
    static void vintages(GuiGraphics g, int[] v, long[] pays, int left, int y, int w) {
        int n = Math.min(v.length, pays.length);
        if (n <= 0) return;
        int minBw = (w + 2) / n - 2;
        String widest = "Vintage " + v[n - 1] + (n > 1 ? "+" : "");
        boolean fullWord = Math.round(MenuFont.at(1).width(widest) * 0.75f) <= minBw - 2;
        for (int k = 0; k < n; k++) {
            int x = left + k * (w + 2) / n, bw = left + (k + 1) * (w + 2) / n - 2 - x;
            g.fill(x, y, x + bw, y + 23, TAN);
            g.fill(x + 1, y + 1, x + bw - 1, y + 22, 0xFFF3EADB);
            String label = v[k] == 0 ? "Fresh" : (fullWord ? "Vintage " : "") + v[k] + (k == n - 1 ? "+" : "");
            middle(g, label, x, y + 3, bw, GREY);
            middle(g, String.format(java.util.Locale.ROOT, "%,d", pays[k]), x, y + 12, bw, INK);
        }
    }

    /** Words in the middle of a small box, smaller when they don't fit. */
    private static void middle(GuiGraphics g, String s, int x, int y, int w, int color) {
        var f = MenuFont.at(1);
        if (f.width(s) <= w - 4) g.drawString(f, s, x + (w - f.width(s) + 1) / 2, y, color, false);
        else smallText(g, s, x + (w - Math.round(f.width(s) * 0.75f) + 1) / 2, y + 1, color);
    }

    /** A little ? to hover for an explanation. */
    static boolean what(GuiGraphics g, int x, int y, int mx, int my) {
        boolean hover = mx >= x && mx < x + 12 && my >= y && my < y + 12;
        rounded(g, x, y, 12, 12, TAN_DARK);
        rounded(g, x + 1, y + 1, 10, 10, hover ? 0xFFFFECE2 : WHITE);
        var f = MenuFont.at(1);
        g.drawString(f, "?", x + (12 - f.width("?") + 1) / 2, y + 2, CORAL_TEXT, false);
        return hover;
    }

    /** The last week's price, drawn like the market's own graph: a coral line, shaded underneath, and the price at any point on hover. */
    private void chart(GuiGraphics g, MenuPayload.Row r, int left, int w, int y) {
        String[] f = r.value().split(",", -1);
        int times = Math.max(1, r.color()); // how many trade at once: the graph is the price of that many
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        double[] v = new double[f.length];
        for (int k = 0; k < f.length; k++) {
            try { v[k] = f[k].isEmpty() ? Double.NaN : Double.parseDouble(f[k]) * times; } catch (NumberFormatException e) { v[k] = Double.NaN; }
            if (!Double.isNaN(v[k])) { lo = Math.min(lo, v[k]); hi = Math.max(hi, v[k]); }
        }
        y += 3;
        int ch = 64, x0 = left + 28, cw = w - 28;
        g.fill(x0, y, x0 + cw, y + ch, 0xFFF3EADB);
        g.fill(x0, y + ch, x0 + cw, y + ch + 1, TAN);
        if (lo <= hi) {
            if (hi - lo < hi * 0.05 + 1e-4) { lo -= hi * 0.05 + 0.01; hi += hi * 0.05 + 0.01; } // hardly moved: a level line in the middle
            smallText(g, unit(hi, times), left, y, DIM);
            smallText(g, unit(Math.max(0, lo), times), left, y + ch - 6, DIM);
            int lx = -1, ly = -1;
            for (int k = 0; k < v.length; k++) {
                if (Double.isNaN(v[k])) { lx = -1; continue; }
                int x = x0 + (v.length == 1 ? 0 : k * (cw - 1) / (v.length - 1)), yy = y + ch - 5 - (int) Math.round((v[k] - lo) / (hi - lo) * (ch - 8));
                if (lx >= 0) {
                    for (int c = lx; c < x; c++) g.fill(c, ly + (yy - ly) * (c - lx) / Math.max(1, x - lx) + 2, c + 1, y + ch, CORAL & 0xFFFFFF | 0x30000000);
                    line(g, lx, ly, x, yy, CORAL);
                }
                else for (int c = x0; c < x; c += 6) g.fill(c, yy, Math.min(x, c + 3), yy + 1, DIM); // before anyone traded it
                lx = x; ly = yy;
            }
            if (lx >= 0) rounded(g, lx - 2, ly - 1, 4, 4, CORAL_DEEP);
            if (view.over(x0, y, cw, ch) && v.length > 1) {
                int k = Math.max(0, Math.min(v.length - 1, Math.round((view.mx - x0) * (v.length - 1) / (float) (cw - 1))));
                if (!Double.isNaN(v[k])) {
                    g.fill(view.mx, y, view.mx + 1, y + ch, GREY);
                    int hours = (v.length - 1 - k) * 168 / v.length;
                    tip = List.of(dev.neoplex.core.rules.PlexSign.in((times > 1 ? times + " for " : "") + unit(v[k], times) + (r.color() < 0 ? "" : " Plex")), hours < 1 ? "Now" : hours < 24 ? hours + (hours == 1 ? " Hour Ago" : " Hours Ago") : hours / 24 + (hours / 24 == 1 ? " Day Ago" : " Days Ago"));
                }
            }
        }
        smallText(g, "7 Days Ago", x0, y + ch + 4, DIM);
        smallText(g, "Now", x0 + cw - Math.round(font.width("Now") * 0.75f), y + ch + 4, DIM);
    }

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

    /** A sheet of plain paper with another peeking out behind it and a folded corner. */
    static void page(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 3, y + 3, x + w + 3, y + h + 3, 0xFFCEBCA4);
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0xFFECE2D2);
        g.fillGradient(x, y, x + w, y + h, 0xFFFAF5EC, 0xFFF4ECDF);
        int s = 12; // folded corner, bottom right
        for (int i = 0; i < s; i++) {
            g.fill(x + w - s + i, y + h - i - 1, x + w, y + h - i, 0xFFECE2D2);  // what's behind
            g.fill(x + w - s, y + h - i - 1, x + w - s + i, y + h - i, 0xFFE8DDCB); // the flap
            g.fill(x + w - s + i, y + h - i - 1, x + w - s + i + 1, y + h - i, 0xFFC4B096);
        }
    }

    /** Smaller grey text for the less important bits. */
    static void smallText(GuiGraphics g, String s, int x, int y, int color) { smallText(g, Component.literal(s).getVisualOrderText(), x, y, color); }
    static void smallText(GuiGraphics g, FormattedCharSequence s, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(MenuFont.at(0.75f), s, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Your face as a small photo taped to the page. */
    private void photo(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.fill(2, 3, 42, 47, 0x30402818);
        g.fill(0, 0, 40, 44, 0xFFFCFAF6);
        g.renderOutline(0, 0, 40, 44, 0xFFB4A898);
        g.fill(4, 4, 36, 36, 0xFFC4E2F0);
        PlayerFaceRenderer.draw(g, minecraft.player.getSkin(), 4, 4, 32);
        g.pose().popPose();
        g.fill(x + 11, y - 4, x + 29, y + 4, 0xD0EEE2C6); // tape
    }

    /** Settler or Drifter as a rubber stamp in the page's top-right corner; hover it for more. */
    private void stamp(GuiGraphics g, String label, int color, int right, int y, int mx, int my) {
        Component c = Component.literal(label.toUpperCase(java.util.Locale.ROOT)).withStyle(s -> s.withFont(BUNGEE));
        float sc = 1.5f;
        int tw = Math.round(font.width(c) * sc), w = tw + 16, h = 21, x = right - w;
        y -= h / 2;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        int ink = (color & 0xFFFFFF) | 0xE0000000;
        g.fill(2, 0, w - 2, 2, ink); g.fill(2, h - 2, w - 2, h, ink);
        g.fill(0, 2, 2, h - 2, ink); g.fill(w - 2, 2, w, h - 2, ink);
        g.fill(1, 1, 3, 3, ink); g.fill(w - 3, 1, w - 1, 3, ink); g.fill(1, h - 3, 3, h - 1, ink); g.fill(w - 3, h - 3, w - 1, h - 1, ink);
        g.pose().pushPose();
        g.pose().translate(8, 4, 0);
        g.pose().scale(sc, sc, 1f);
        g.drawString(MenuFont.at(sc), c, 0, 0, ink, false);
        g.pose().popPose();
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

    /** A price on the graph: whole for a bundle, since money is whole, and up to 2 decimals for one item. */
    static String unit(double v, int times) { return times > 1 ? String.format(java.util.Locale.ROOT, "%,d", Math.round(v)) : dev.neoplex.core.rules.StockMath.each(v); }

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
        var body = new ArrayList<>(font.split(Component.literal(dev.neoplex.core.rules.PlexSign.in(asking[1])), bw - 24));
        int maxLines = Math.max(1, (height - 20 - 34 - 44) / 11); // always fits on screen
        while (body.size() > maxLines) body.remove(body.size() - 1);
        int bh = 34 + body.size() * 11 + 14 + 18 + 12;
        int x = (width - bw) / 2, y = (height - bh) / 2;
        folder(g, x - 8, y - 8, bw + 16, bh + 16);
        page(g, x, y, bw, bh);
        pageTitle = asking[0]; pageInfo = "";
        title(g, x + 14, y + 9, bw - 28);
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
        hits.add(new Hit(okX, by, okX + okW, by + 18, () -> { asking = null; settle(); send(cmd); }));
        hits.add(new Hit(noX, by, noX + noW, by + 18, () -> { asking = null; settle(); }));
    }

    /** The second click of a double click does nothing. */
    private void settle() { quietUntil = net.minecraft.Util.getMillis() + 250; }

    private void submitInput(int n) {
        String text = boxes.get(n).getValue().trim();
        if (isSearch(boxCommands.get(n))) searched = text;
        else if (text.isEmpty() || amounts.contains(boxes.get(n)) && boxCommands.get(n).startsWith(MenuPayload.CONFIRM) && text.matches("0+")) return; // no Plex at all; a setting can be 0
        boxes.get(n).setFocused(false);
        if (boxCommands.get(n).startsWith(MenuPayload.CONFIRM)) text = text.replace('|', '/'); // it splits the question from the command
        run(boxCommands.get(n).replace("{}", text));
        if (boxCommands.get(n).startsWith("opm ")) { boxes.get(n).setValue(""); boxes.get(n).setFocused(true); } // ready for the next message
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

    /** The page's title: big dark Bungee letters with a short coral underline, then a few small words about it. */
    private void title(GuiGraphics g, int x, int y, int maxW) {
        Component c = Component.literal(pageTitle.toUpperCase(java.util.Locale.ROOT)).withStyle(st -> st.withFont(BUNGEE));
        if (font.width(c) * 1.5f > maxW) c = Component.literal(font.plainSubstrByWidth(pageTitle, Math.round(maxW / 1.5f)));
        int w = Math.round(font.width(c) * 1.5f);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(1.5f, 1.5f, 1f);
        g.drawString(MenuFont.at(1.5f), c, 0, 0, INK, false);
        g.pose().popPose();
        g.fill(x, y + 17, x + w, y + 19, CORAL);
        if (!pageInfo.isEmpty() && w + 10 + font.width(pageInfo) * 0.75f <= maxW) smallText(g, pageInfo, x + w + 10, y + 6, GREY);
    }

    void mainButton(GuiGraphics g, int x, int y, int w, int h, boolean hover, String label) { pill(g, x, y, w, h, label, true, hover); }
    void plainButton(GuiGraphics g, int x, int y, int w, int h, boolean hover, String label) { pill(g, x, y, w, h, label, false, hover); }

    /** A small paper note by the mouse: first line in ink, the rest grey. */
    void tooltip(GuiGraphics g, List<String> lines, int mx, int my) {
        List<String> shown = lines.stream().map(dev.neoplex.core.rules.PlexSign::in).toList();
        int tw = 0;
        for (String l : shown) tw = Math.max(tw, font.width(l));
        int th = shown.size() * 10 + 6, tx = mx + 12, ty = my - 4;
        if (tx + tw + 10 > width) tx = mx - tw - 18;
        if (ty + th + 4 > height) ty = height - th - 4;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        note(g, tx - 2, ty - 3, tw + 14, th + 6, tipColor == 0 ? CORAL : tipColor);
        for (int i = 0; i < shown.size(); i++) g.drawString(font, shown.get(i), tx + 7, ty + 3 + i * 10, i == 0 ? INK : GREY, false);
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

    private int maxScroll;
    private Component reply;
    private long replyAt;

    /** A server reply that arrived while the menu is open, shown at its foot since chat is hidden behind it. */
    void reply(Component message) {
        String text = message.getString();
        if (text.startsWith("\u258D")) text = text.substring(1).stripLeading(); // the chat marker has no glyph here
        if (page.equals("teamchat") && text.startsWith("[")) return; // a team message, already in the list
        reply = Component.literal(text);
        replyAt = net.minecraft.Util.getMillis();
    }

    private void run(String command) {
        if (command.startsWith("\u0000input")) { submitInput(Integer.parseInt(command.substring(6))); return; }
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
            if (parts.length == 4) { asking = parts; settle(); return; }
        }
        send(command);
    }

    private void send(String command) {
        if (minecraft == null || minecraft.player == null || command.isEmpty()) return;
        minecraft.player.connection.sendCommand(command);
        if (command.startsWith("gov building ") && (command.startsWith("gov building newbox ") || command.contains(" mark ") || command.endsWith(" resize") || command.endsWith(" showplot") || command.endsWith(" areas"))) { onClose(); return; } // the rest happens in the world
        if (command.startsWith("land buy") || command.startsWith("land split picked") || command.startsWith("land join picked") || command.startsWith("land sell")) { LandMap.clearPicked(); page = LandMap.page(); }
        if (command.startsWith("gov land ")) { LandMap.clearPicked(); if (tab == 1) page = LandMap.page(); }
        refreshIn = 6; // ask for fresh numbers once the command has run
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (net.minecraft.Util.getMillis() < quietUntil) return true;
        if (asking == null) {
            boolean typed = false;
            for (var b : boxes) {
                boolean in = b.visible && mx >= b.getX() - 4 && mx <= b.getX() + b.getWidth() + 4 && my >= b.getY() - 4 && my <= b.getY() + 13;
                boolean already = b.isFocused();
                b.setFocused(in);
                if (in) { b.mouseClicked(mx, my, button); typed = true; }
                if (in && !already && amounts.contains(b)) { b.moveCursorToEnd(false); b.setHighlightPos(0); } // typing replaces the amount that's there
            }
            if (typed) return true;
        }
        if (asking == null && onLand() && mapShown && LandMap.mousePressed(mx, my, button)) {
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
        var input = typing();
        if (input != null) return input.charTyped(c, mods);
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
        if (onLand() && mapShown && LandMap.mouseScrolled(mx, my, dy)) return true;
        scroll = Math.max(0, Math.min(maxScroll, scroll - dy * 22));
        return true;
    }
}

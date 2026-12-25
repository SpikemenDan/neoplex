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
    static final int CORAL = 0xFFFF8559, WHITE = 0xFFFFFFFF, GREY = 0xFFB8B8B8, DIM = 0xFF8A8A8A, LINE = 0x22FFFFFF;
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
        boolean inputShown = false;
        int w = Math.min(440, width - 40), left = (width - w) / 2, top = height < 420 ? 34 : height / 2 - 110; // short windows use the full height
        panel(g, left - 14, top - 22, w + 28, height - 10 - (top - 22));

        if (data == null || data.tabs().isEmpty()) {
            g.drawCenteredString(font, "Loading…", width / 2, height / 2, GREY);
            return;
        }

        // Tabs: the open one is a coral ribbon on the panel's top edge, like the quest book's titles; the others plain text.
        int tx = left;
        for (int i = 0; i < data.tabs().size(); i++) {
            String t = data.tabs().get(i).title();
            int tw = font.width(t);
            boolean hover = mx >= tx - 6 && mx <= tx + tw + 6 && my >= top - 12 && my <= top + 8;
            if (i == tab) ribbon(g, tx - 7, top - 12, tw + 14, t);
            else g.drawString(font, t, tx, top - 8, hover ? WHITE : DIM, false);
            final int idx = i;
            hits.add(new Hit(tx - 6, top - 12, tx + tw + 6, top + 8, () -> { if (tab != idx || !page.isEmpty()) { tab = idx; scroll = 0; page = data.tabs().get(idx).title().equals("Land") ? LandMap.page() : ""; request(tab, page); } }));
            tx += tw + 18;
        }

        // Rows, scrolled inside the area below the tabs.
        boolean showReply = reply != null && net.minecraft.Util.getMillis() - replyAt < 10000;
        int areaTop = top + 16, areaBottom = height - 42; // room for a reply is always kept, so nothing moves when one arrives
        int y = areaTop - (int) scroll;
        g.enableScissor(left - 4, areaTop - 2, left + w + 4, areaBottom);
        int contentStart = y;
        List<MenuPayload.Row> rows = data.tabs().get(tab).rows();
        for (MenuPayload.Row r : rows) {
            switch (r.kind()) {
                case MenuPayload.HEADING -> {
                    if (onLand() && LandMap.compact(areaTop, areaBottom)) continue;
                    int hx = left;
                    if (tab == 0 && minecraft != null && minecraft.player != null) {
                        PlayerFaceRenderer.draw(g, minecraft.player.getSkin(), left, y, 16);
                        hx += 22;
                    }
                    g.pose().pushPose();
                    g.pose().translate(hx, y + 1, 0);
                    g.pose().scale(1.6f, 1.6f, 1f);
                    g.drawString(font, r.label(), 0, 0, WHITE, true);
                    g.pose().popPose();
                    List<MenuPayload.Row> actions = new ArrayList<>();
                    for (int k = rows.indexOf(r) + 1; k < rows.size() && rows.get(k).kind() == MenuPayload.ACTION; k++) actions.add(rows.get(k));
                    int nameEnd = hx + Math.round(font.width(r.label()) * 1.6f);
                    if (!r.value().isEmpty()) {
                        if (actions.isEmpty()) g.drawString(font, r.value(), left + w - font.width(r.value()), y + 5, 0xFF000000 | r.color(), true);
                        else {
                            g.drawString(font, r.value(), nameEnd + 10, y + 5, 0xFF000000 | r.color(), true);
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
                    g.drawString(font, r.label(), left, y, CORAL, false);
                    y += 14;
                }
                case MenuPayload.ROW -> {
                    boolean hover = mx >= left && mx <= left + w && my >= y - 2 && my < y + 18 && my >= areaTop && my < areaBottom;
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    if (!ic.isEmpty()) { ring(g, left - 2, y - 2, hover); g.renderItem(ic, left, y); lx += 26; }
                    g.drawString(font, r.label(), lx, y + 4, LABEL, false);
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
                        g.drawString(font, line, left, y, DIM, false);
                        y += 11;
                    }
                    y += 3;
                }
                case MenuPayload.LINK -> {
                    boolean hover = mx >= left && mx <= left + w && my >= y - 2 && my < y + 18 && my >= areaTop && my < areaBottom;
                    if (hover) g.fill(left - 4, y - 2, left + w + 4, y + 18, 0xFF1A1A1A);
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    if (!ic.isEmpty()) { ring(g, left - 2, y - 2, hover); g.renderItem(ic, left, y); lx += 26; }
                    g.drawString(font, r.label(), lx, y + 4, WHITE, false);
                    String v = r.value();
                    int maxV = w - (lx - left) - font.width(r.label()) - 26;
                    if (font.width(v) > maxV && maxV > 20) v = font.plainSubstrByWidth(v, maxV - 6) + "…";
                    g.drawString(font, "›", left + w - font.width("›"), y + 4, hover ? CORAL : DIM, false);
                    g.drawString(font, v, left + w - 10 - font.width(v), y + 4, value(r.color()), false);
                    if (y + 18 > areaTop && y < areaBottom) { String c = r.command(); hits.add(new Hit(left - 4, Math.max(y - 2, areaTop), left + w + 4, Math.min(y + 18, areaBottom), () -> run(c))); }
                    y += 24;
                }
                case MenuPayload.BACK -> {
                    String t = "‹ " + r.label();
                    boolean hover = mx >= left && mx <= left + font.width(t) && my >= y - 2 && my < y + 10;
                    g.drawString(font, t, left, y, hover ? CORAL : DIM, false);
                    String c = r.command();
                    hits.add(new Hit(left, y - 2, left + font.width(t), y + 10, () -> run(c)));
                    y += 16;
                }
                case MenuPayload.INPUT -> {
                    y += 2;
                    g.drawString(font, r.label(), left, y + 4, LABEL, false);
                    String saveLabel = r.icon().isEmpty() ? "Save" : r.icon(); // an input row's icon field names its button
                    int bw = font.width(saveLabel) + 20;
                    int iw = Math.min(180, w - font.width(r.label()) - bw - 24);
                    input.setX(left + w - bw - 8 - iw); input.setY(y); input.setWidth(iw);
                    input.visible = y >= areaTop && y + 16 <= areaBottom;
                    inputShown = input.visible;
                    inputCommand = r.command();
                    if (input.visible) input.render(g, mx, my, delta);
                    drawButton(g, saveLabel, "\u0000input", left + w - bw, y - 1, bw, 18, mx, my, areaTop, areaBottom);
                    y += 26;
                }
                case MenuPayload.MAP -> {
                    y += LandMap.render(g, font, left, y, w, mx, my, r.value(), r.label(), areaTop, areaBottom);
                }
                default -> {}
            }
        }
        g.disableScissor();
        if (!inputShown && input != null) { input.visible = false; if (input.isFocused()) input.setFocused(false); }
        int contentH = y - contentStart;
        maxScroll = Math.max(0, contentH - (areaBottom - areaTop));
        if (scroll > maxScroll) scroll = maxScroll;

        if (showReply) {
            int ry = height - 38; // a second line covers the key hint while the reply shows
            var lines = font.split(reply, w);
            int bottom = ry + (lines.size() > 1 ? 21 : 11);
            g.fill(left - 4, ry - 3, left + w + 4, bottom, 0xFF1A1A1A);
            g.fill(left - 4, ry - 3, left - 2, bottom, CORAL);
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), left + 2, ry + i * 10, WHITE, true);
        }
        if (asking != null) drawConfirm(g, mx, my);
        String hint = "Esc to Close · Press " + StatusDisplay.CYCLE.getTranslatedKeyMessage().getString() + " to Change the Corner Display";
        if (!(showReply && font.split(reply, w).size() > 1)) g.drawString(font, hint, left + w - font.width(hint), height - 22, DIM, false);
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
        int bh = 22 + body.size() * 11 + 14 + 18 + 12;
        int x = (width - bw) / 2, y = (height - bh) / 2;
        panel(g, x, y, bw, bh);
        int rw = Math.min(bw - 24, font.width(asking[0]) + 16);
        ribbon(g, x + 12, y - 6, rw, font.plainSubstrByWidth(asking[0], rw - 8));
        int ty = y + 22;
        for (var line : body) { g.drawString(font, line, x + 12, ty, LABEL, false); ty += 11; }
        int by = y + bh - 30;
        int okW = font.width(asking[2]) + 20, noW = font.width("Cancel") + 20;
        int okX = x + bw - 12 - okW, noX = okX - 8 - noW;
        boolean okHover = mx >= okX && mx <= okX + okW && my >= by && my <= by + 18;
        boolean noHover = mx >= noX && mx <= noX + noW && my >= by && my <= by + 18;
        g.fill(okX, by, okX + okW, by + 18, okHover ? 0xFFFF9A75 : CORAL);
        stitches(g, okX + 2, by + 2, okW - 4, 14);
        g.drawString(font, asking[2], okX + 10, by + 5, WHITE, true);
        g.fill(noX, by, noX + noW, by + 18, noHover ? 0xFF2B2B2B : 0xFF1F1F1F);
        if (noHover) g.fill(noX, by + 17, noX + noW, by + 18, CORAL);
        g.drawString(font, "Cancel", noX + 10, by + 5, WHITE, false);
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

    /** Flat buttons; on hover a coral line grows from the middle. Buy, Pay and the like are solid coral. */
    private void drawButton(GuiGraphics g, String label, String cmd, int x, int y, int bw, int bh, int mx, int my, int areaTop, int areaBottom) {
        boolean hover = mx >= x && mx <= x + bw && my >= y && my <= y + bh && my >= areaTop && my < areaBottom;
        boolean main = isMain(label);
        String key = label + "@" + x;
        long now = net.minecraft.Util.getMillis();
        if (hover) hoverSince.putIfAbsent(key, now); else hoverSince.remove(key);
        if (main) {
            g.fill(x, y, x + bw, y + bh, hover ? 0xFFFF9A75 : CORAL);
            stitches(g, x + 2, y + 2, bw - 4, bh - 4);
        } else {
            g.fill(x, y, x + bw, y + bh, hover ? 0xFF2B2B2B : 0xFF1F1F1F);
            if (hover) {
                float t = Math.min(1f, (now - hoverSince.get(key)) / 160f);
                int half = Math.round(bw / 2f * (1 - (1 - t) * (1 - t)));
                g.fill(x + bw / 2 - half, y + bh - 1, x + bw / 2 + half, y + bh, CORAL);
            }
        }
        g.drawString(font, label, x + (bw - font.width(label)) / 2, y + 5, WHITE, main);
        if (y + bh > areaTop && y < areaBottom) hits.add(new Hit(x, Math.max(y, areaTop), x + bw, Math.min(y + bh, areaBottom), () -> run(cmd))); // also when partly scrolled out
    }

    static boolean isMain(String label) {
        for (String p : new String[] {"Buy ", "Pay ", "Donate", "Make ", "Become a Settler", "Hire"}) if (label.startsWith(p)) return true;
        return false;
    }

    static final int LABEL = 0xFFA0A0A0, PANEL = 0xF2121212, CORAL_DARK = 0xFFB9502C;

    /** Values keep their meaning colour (green, red, coral), and anything plain is white. */
    static int value(int rgb) {
        int c = rgb & 0xFFFFFF;
        return c == 0 || c == 0xB8B8B8 || c == 0xE0E0E0 || c == 0xFFFFFF ? WHITE : 0xFF000000 | c;
    }

    /** The panel: near-black, a 2 px coral frame with nicked corners, and a soft shadow. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 3, y + 3, x + w + 3, y + h + 3, 0x55000000);
        g.fill(x + 1, y, x + w - 1, y + h, CORAL);
        g.fill(x, y + 1, x + w, y + h - 1, CORAL);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
    }

    /** A coral ribbon with folded darker ends and white stitches, as on the quest book's chapter titles. */
    void ribbon(GuiGraphics g, int x, int y, int w, String text) {
        g.fill(x - 4, y + 3, x, y + 16, CORAL_DARK);
        g.fill(x + w, y + 3, x + w + 4, y + 16, CORAL_DARK);
        g.fill(x, y, x + w, y + 16, CORAL);
        stitches(g, x + 2, y + 2, w - 4, 12);
        g.drawString(font, text, x + (w - font.width(text)) / 2, y + 4, WHITE, true);
    }

    static void stitches(GuiGraphics g, int x, int y, int w, int h) {
        for (int i = 0; i < w; i += 4) { g.fill(x + i, y, x + i + 2, y + 1, 0x99FFFFFF); g.fill(x + i, y + h - 1, x + i + 2, y + h, 0x99FFFFFF); }
    }

    /** A round ring behind an item icon, grey or coral, like the quest book's circles. */
    static void ring(GuiGraphics g, int x, int y, boolean on) {
        int col = on ? CORAL : 0xFF3A3A3A;
        int[] span = {6, 4, 2, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 2, 4, 6}; // a 20 px circle, row by row
        for (int i = 0; i < 20; i++) {
            int si = i < 1 ? 0 : i > 18 ? 17 : i - 1;
            int inset = i == 0 || i == 19 ? 7 : span[si];
            g.fill(x + inset, y + i, x + 20 - inset, y + i + 1, col);
        }
        int[] inner = {5, 3, 2, 1, 1, 0, 0, 0, 0, 0, 0, 1, 1, 2, 3, 5};
        for (int i = 0; i < 16; i++) g.fill(x + 2 + inner[i], y + 2 + i, x + 18 - inner[i], y + 3 + i, 0xFF1A1A1A);
    }

    private int maxScroll;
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
        if (asking == null && onLand() && LandMap.mousePressed(mx, my, button)) return true;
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

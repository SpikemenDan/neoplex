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
        request(lastTab, "");
    }

    static void request(int tab, String page) {
        PacketDistributor.sendToServer(new MenuRequestPayload(tab, page));
    }

    @Override
    protected void init() {
        input = new net.minecraft.client.gui.components.EditBox(font, 0, 0, 150, 16, Component.literal("Text"));
        input.setMaxLength(48);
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

    @Override
    public void onClose() {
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
        int w = Math.min(440, width - 40), left = (width - w) / 2, top = Math.max(16, height / 2 - 120);

        if (data == null || data.tabs().isEmpty()) {
            g.drawCenteredString(font, "Loading…", width / 2, height / 2, GREY);
            return;
        }

        // Tabs, with a coral underline that slides to the one you pick.
        int tx = left;
        int selX = left, selW = 0;
        for (int i = 0; i < data.tabs().size(); i++) {
            String t = data.tabs().get(i).title();
            int tw = font.width(t);
            boolean hover = mx >= tx - 2 && mx <= tx + tw + 2 && my >= top - 2 && my <= top + 12;
            g.drawString(font, t, tx, top, i == tab ? WHITE : hover ? 0xFFDDDDDD : DIM, true);
            if (i == tab) { selX = tx; selW = tw; }
            final int idx = i;
            hits.add(new Hit(tx - 2, top - 2, tx + tw + 2, top + 12, () -> { if (tab != idx || !page.isEmpty()) { tab = idx; scroll = 0; page = ""; request(tab, page); } }));
            tx += tw + 14;
        }
        if (underlineX < 0) { underlineX = selX; underlineW = selW; }
        underlineX += (selX - underlineX) * Math.min(1f, delta * 0.45f + 0.15f);
        underlineW += (selW - underlineW) * Math.min(1f, delta * 0.45f + 0.15f);
        g.fill(Math.round(underlineX), top + 11, Math.round(underlineX + underlineW), top + 13, CORAL);
        g.fill(left, top + 14, left + w, top + 15, LINE);

        // Rows, scrolled inside the area below the tabs.
        boolean showReply = reply != null && net.minecraft.Util.getMillis() - replyAt < 10000;
        int areaTop = top + 24, areaBottom = height - (showReply ? 52 : 28);
        int y = areaTop - (int) scroll;
        g.enableScissor(left - 4, areaTop - 2, left + w + 4, areaBottom);
        int contentStart = y;
        List<MenuPayload.Row> rows = data.tabs().get(tab).rows();
        for (MenuPayload.Row r : rows) {
            switch (r.kind()) {
                case MenuPayload.HEADING -> {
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
                    g.drawString(font, r.label(), left, y, CORAL, true);
                    y += 13;
                }
                case MenuPayload.ROW -> {
                    boolean hover = mx >= left && mx <= left + w && my >= y - 2 && my < y + 18 && my >= areaTop && my < areaBottom;
                    if (hover) g.fill(left - 4, y - 2, left + w + 4, y + 18, 0x14FFFFFF);
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    if (!ic.isEmpty()) { g.renderItem(ic, left, y); lx += 22; }
                    g.drawString(font, r.label(), lx, y + 4, GREY, true);
                    String v = r.value();
                    int maxV = w - (lx - left) - font.width(r.label()) - 12;
                    if (font.width(v) > maxV && maxV > 20) v = font.plainSubstrByWidth(v, maxV - 6) + "…";
                    g.drawString(font, v, left + w - font.width(v), y + 4, 0xFF000000 | r.color(), true);
                    g.fill(left, y + 19, left + w, y + 20, LINE);
                    y += 22;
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
                        g.drawString(font, line, left, y, DIM, true);
                        y += 11;
                    }
                    y += 3;
                }
                case MenuPayload.LINK -> {
                    boolean hover = mx >= left && mx <= left + w && my >= y - 2 && my < y + 18 && my >= areaTop && my < areaBottom;
                    if (hover) g.fill(left - 4, y - 2, left + w + 4, y + 18, 0x1AFF8559);
                    int lx = left;
                    ItemStack ic = icon(r.icon());
                    if (!ic.isEmpty()) { g.renderItem(ic, left, y); lx += 22; }
                    g.drawString(font, r.label(), lx, y + 4, hover ? WHITE : 0xFFE6E6E6, true);
                    String v = r.value();
                    int maxV = w - (lx - left) - font.width(r.label()) - 26;
                    if (font.width(v) > maxV && maxV > 20) v = font.plainSubstrByWidth(v, maxV - 6) + "…";
                    g.drawString(font, "›", left + w - font.width("›"), y + 4, hover ? CORAL : DIM, true);
                    g.drawString(font, v, left + w - 10 - font.width(v), y + 4, 0xFF000000 | r.color(), true);
                    g.fill(left, y + 19, left + w, y + 20, LINE);
                    if (y + 18 > areaTop && y < areaBottom) { String c = r.command(); hits.add(new Hit(left - 4, Math.max(y - 2, areaTop), left + w + 4, Math.min(y + 18, areaBottom), () -> run(c))); }
                    y += 22;
                }
                case MenuPayload.BACK -> {
                    String t = "‹ " + r.label();
                    boolean hover = mx >= left && mx <= left + font.width(t) && my >= y - 2 && my < y + 10;
                    g.drawString(font, t, left, y, hover ? CORAL : DIM, true);
                    String c = r.command();
                    hits.add(new Hit(left, y - 2, left + font.width(t), y + 10, () -> run(c)));
                    y += 16;
                }
                case MenuPayload.INPUT -> {
                    y += 2;
                    g.drawString(font, r.label(), left, y + 4, GREY, true);
                    int bw = font.width("Save") + 20;
                    int iw = Math.min(180, w - font.width(r.label()) - bw - 24);
                    input.setX(left + w - bw - 8 - iw); input.setY(y); input.setWidth(iw);
                    input.visible = y >= areaTop && y + 16 <= areaBottom;
                    inputShown = input.visible;
                    inputCommand = r.command();
                    if (input.visible) input.render(g, mx, my, delta);
                    drawButton(g, "Save", "\u0000input", left + w - bw, y - 1, bw, 18, mx, my, areaTop, areaBottom);
                    y += 26;
                }
                case MenuPayload.MAP -> {
                    String[] lines = r.value().split("/");
                    int cw = lines.length == 0 ? 0 : lines[0].length(), ch = lines.length;
                    int cell = 20, mw = cw * cell, mh = ch * cell;
                    int my0 = y;
                    boolean terrain = TerrainMap.update(cw, ch);
                    if (terrain) g.blit(TerrainMap.ID, left, y, mw, mh, 0, 0, TerrainMap.textureWidth(), TerrainMap.textureHeight(), TerrainMap.textureWidth(), TerrainMap.textureHeight());
                    else g.fill(left, y, left + mw, y + mh, 0xFF202020);
                    // claims on top: a tint plus an outline where the owner changes
                    for (int zi = 0; zi < ch; zi++)
                        for (int xi = 0; xi < cw; xi++) {
                            char c = lines[zi].charAt(xi);
                            int cx = left + xi * cell, cy = y + zi * cell;
                            int tint = claimColor(c);
                            if (c == 'r') { g.fill(cx, cy, cx + cell, cy + cell, 0x30000000); continue; }
                            g.fill(cx, cy, cx + cell, cy + cell, (tint & 0xFFFFFF) | 0x66000000);
                            int edge = tint | 0xFF000000;
                            if (zi == 0 || lines[zi - 1].charAt(xi) != c) g.fill(cx, cy, cx + cell, cy + 1, edge);
                            if (zi == ch - 1 || lines[zi + 1].charAt(xi) != c) g.fill(cx, cy + cell - 1, cx + cell, cy + cell, edge);
                            if (xi == 0 || lines[zi].charAt(xi - 1) != c) g.fill(cx, cy, cx + 1, cy + cell, edge);
                            if (xi == cw - 1 || lines[zi].charAt(xi + 1) != c) g.fill(cx + cell - 1, cy, cx + cell, cy + cell, edge);
                        }
                    // faint chunk grid
                    for (int xi = 1; xi < cw; xi++) g.fill(left + xi * cell, y, left + xi * cell + 1, y + mh, 0x18FFFFFF);
                    for (int zi = 1; zi < ch; zi++) g.fill(left, y + zi * cell, left + mw, y + zi * cell + 1, 0x18FFFFFF);
                    g.renderOutline(left - 1, y - 1, mw + 2, mh + 2, 0x55FFFFFF);
                    // you: a small arrow where you stand, pointing the way you face
                    if (minecraft != null && minecraft.player != null) {
                        var pl = minecraft.player;
                        double ox = (pl.chunkPosition().x - cw / 2) * 16, oz = (pl.chunkPosition().z - ch / 2) * 16;
                        float px = left + (float) ((pl.getX() - ox) / 16.0 * cell), pz = y + (float) ((pl.getZ() - oz) / 16.0 * cell);
                        g.pose().pushPose();
                        g.pose().translate(px, pz, 0);
                        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(pl.getYRot() + 180f));
                        g.fill(-1, -4, 1, 4, 0xFF000000); g.fill(-3, -2, 3, 0, 0xFF000000);
                        g.fill(-1, -3, 1, 3, WHITE); g.fill(-2, -2, 2, -1, WHITE); g.fill(-3, -1, 3, 0, WHITE);
                        g.pose().popPose();
                    }
                    String[] names = r.label().split("\\|");
                    char[] codes = {'m', 'g', 'o', 'r'};
                    int lx = left + mw + 18, ly = y + 4;
                    for (int k = 0; k < names.length && k < codes.length; k++) {
                        int col = claimColor(codes[k]);
                        if (codes[k] == 'r') g.renderOutline(lx, ly, 9, 9, 0x88FFFFFF);
                        else { g.fill(lx, ly, lx + 9, ly + 9, (col & 0xFFFFFF) | 0x88000000); g.renderOutline(lx, ly, 9, 9, col | 0xFF000000); }
                        g.drawString(font, names[k], lx + 15, ly + 1, GREY, true);
                        ly += 16;
                    }
                    g.fill(lx + 3, ly + 1, lx + 6, ly + 9, WHITE); g.fill(lx + 1, ly + 3, lx + 8, ly + 5, WHITE);
                    g.drawString(font, "You", lx + 15, ly + 1, GREY, true);
                    y = my0 + mh + 8;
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
            int ry = height - 44;
            g.fill(left - 4, ry - 4, left + w + 4, ry + 18, 0xAA000000);
            g.fill(left - 4, ry - 4, left - 2, ry + 18, CORAL);
            var lines = font.split(reply, w);
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), left + 2, ry + i * 10, WHITE, true);
        }
        if (asking != null) drawConfirm(g, mx, my);
        String hint = "Esc to Close · Press " + StatusDisplay.CYCLE.getTranslatedKeyMessage().getString() + " to Change the Corner Display";
        if (tx + 10 + font.width(hint) <= left + w) g.drawString(font, hint, left + w - font.width(hint), top, DIM, true);
        else g.drawString(font, hint, left + w - font.width(hint), height - 18, DIM, true);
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
        var body = font.split(Component.literal(asking[1]), bw - 24);
        int bh = 34 + body.size() * 11 + 14 + 18 + 12;
        int x = (width - bw) / 2, y = (height - bh) / 2;
        g.fill(x, y, x + bw, y + bh, 0xF01A1A1E);
        g.fill(x, y, x + bw, y + 2, CORAL);
        g.renderOutline(x, y, bw, bh, 0x33FFFFFF);
        g.pose().pushPose();
        g.pose().translate(x + 12, y + 12, 0);
        g.pose().scale(1.4f, 1.4f, 1f);
        g.drawString(font, asking[0], 0, 0, WHITE, true);
        g.pose().popPose();
        int ty = y + 34;
        for (var line : body) { g.drawString(font, line, x + 12, ty, GREY, true); ty += 11; }
        int by = y + bh - 30;
        int okW = font.width(asking[2]) + 20, noW = font.width("Cancel") + 20;
        int okX = x + bw - 12 - okW, noX = okX - 8 - noW;
        boolean okHover = mx >= okX && mx <= okX + okW && my >= by && my <= by + 18;
        boolean noHover = mx >= noX && mx <= noX + noW && my >= by && my <= by + 18;
        g.fill(okX, by, okX + okW, by + 18, okHover ? 0xFFFF9A75 : CORAL);
        g.drawString(font, asking[2], okX + 10, by + 5, WHITE, true);
        g.fill(noX, by, noX + noW, by + 18, noHover ? 0x55FFFFFF : 0x33FFFFFF);
        g.drawString(font, "Cancel", noX + 10, by + 5, WHITE, true);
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

    private void drawButton(GuiGraphics g, String label, String cmd, int x, int y, int bw, int bh, int mx, int my, int areaTop, int areaBottom) {
        boolean hover = mx >= x && mx <= x + bw && my >= y && my <= y + bh && my >= areaTop && my < areaBottom;
        g.fill(x, y, x + bw, y + bh, hover ? 0x55FF8559 : 0x66000000);
        g.renderOutline(x, y, bw, bh, hover ? CORAL : 0xCCFFFFFF);
        g.drawString(font, label, x + 10, y + 5, WHITE, true);
        if (y >= areaTop - 2 && y + bh <= areaBottom) hits.add(new Hit(x, y, x + bw, y + bh, () -> run(cmd)));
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
        if (command.startsWith(MenuPayload.PAGE)) { page = command.substring(MenuPayload.PAGE.length()); scroll = 0; request(tab, page); return; }
        if (command.startsWith(MenuPayload.CONFIRM)) {
            String[] parts = command.substring(MenuPayload.CONFIRM.length()).split("\\|", 4);
            if (parts.length == 4) { asking = parts; return; }
        }
        send(command);
    }

    private void send(String command) {
        if (minecraft == null || minecraft.player == null || command.isEmpty()) return;
        minecraft.player.connection.sendCommand(command);
        refreshIn = 6; // ask for fresh numbers once the command has run
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (asking == null && input != null && input.visible) {
            boolean in = mx >= input.getX() && mx <= input.getX() + input.getWidth() && my >= input.getY() && my <= input.getY() + input.getHeight();
            input.setFocused(in);
            if (in) { input.mouseClicked(mx, my, button); return true; }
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
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (asking != null) return true;
        scroll = Math.max(0, Math.min(maxScroll, scroll - dy * 22));
        return true;
    }
}

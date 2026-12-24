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
        request(lastTab);
    }

    static void request(int tab) {
        PacketDistributor.sendToServer(new MenuRequestPayload(tab));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (ClientStatus.menuVersion != seenVersion && ClientStatus.menu != null) {
            seenVersion = ClientStatus.menuVersion;
            data = ClientStatus.menu;
            if (data.tabs().isEmpty()) tab = 0; else tab = Math.min(tab, data.tabs().size() - 1);
        }
        if (refreshIn > 0 && --refreshIn == 0) request(tab);
        if (ClientStatus.current == null) onClose(); // left the server, or the rules went off
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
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
            hits.add(new Hit(tx - 2, top - 2, tx + tw + 2, top + 12, () -> { tab = idx; scroll = 0; }));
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
                default -> {}
            }
        }
        g.disableScissor();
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
        String hint = "Esc to Close · Press " + StatusDisplay.CYCLE.getTranslatedKeyMessage().getString() + " to Change the Corner Display";
        if (tx + 10 + font.width(hint) <= left + w) g.drawString(font, hint, left + w - font.width(hint), top, DIM, true);
        else g.drawString(font, hint, left + w - font.width(hint), height - 18, DIM, true);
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
        if (minecraft == null || minecraft.player == null || command.isEmpty()) return;
        minecraft.player.connection.sendCommand(command);
        refreshIn = 6; // ask for fresh numbers once the command has run
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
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
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - dy * 22));
        return true;
    }
}

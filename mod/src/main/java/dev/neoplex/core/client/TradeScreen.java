package dev.neoplex.core.client;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.TradePayload;
import dev.neoplex.core.rules.PlexSign;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Player-to-player trade screen drawn in the Neoplex coral-folder and cream-paper theme (matching
 * NeoplexScreen and LecternScreen). It stands in for the 6-row trade chest sent by the server (see
 * TradePayload), using real container clicks for your offer & inventory and direct slot presses for buttons
 * so there is zero cursor flicker and full server authority.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class TradeScreen extends Screen implements MenuAccess<ChestMenu> {
    private static final int W = 396, H = 228, PAGE_W = 186, OFFER_H = 96, BOT_H = 91;
    private static final int INV_W = 178, SUM_W = 194;
    private static final int SLOT = 18;
    private static final int[] MONEY_STEPS = {1, 8, 64, 512};
    private static final int MY_ACCEPT = 47, CANCEL = 49;

    private static final int CORAL = NeoplexScreen.CORAL, CORAL_DARK = NeoplexScreen.CORAL_DARK,
            CORAL_DEEP = NeoplexScreen.CORAL_DEEP, CORAL_LIGHT = NeoplexScreen.CORAL_LIGHT,
            CORAL_TEXT = NeoplexScreen.CORAL_TEXT, INK = NeoplexScreen.INK, GREY = NeoplexScreen.GREY,
            DIM = NeoplexScreen.DIM, WHITE = NeoplexScreen.WHITE, TAN = NeoplexScreen.TAN,
            TAN_DARK = NeoplexScreen.TAN_DARK, CREAM = NeoplexScreen.CREAM,
            GREEN = NeoplexScreen.STAMP_GREEN, RED = NeoplexScreen.STAMP_RED;

    private final ChestMenu menu;
    private CompoundTag data;
    private UUID partnerUuid;
    private int heard;
    private String say = "";
    private long saidAt;

    private record Hit(int x, int y, int w, int h, Runnable left, Runnable right) {
        boolean at(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }
    private record SlotBox(int x, int y, int slotId, boolean interactive) {
        boolean at(double mx, double my) { return mx >= x && my >= y && mx < x + SLOT && my < y + SLOT; }
    }

    private final List<Hit> hits = new ArrayList<>();
    private final List<SlotBox> slotBoxes = new ArrayList<>();
    private List<String> noteTip;
    private int noteTipColor;
    private ItemStack itemTip = ItemStack.EMPTY;

    // Simple left/right drag-split state for real slots
    private int dragStartSlot = -1;
    private int dragButton = -1;
    private final Set<Integer> dragSlots = new LinkedHashSet<>();

    @SubscribeEvent
    public static void opening(ScreenEvent.Opening e) {
        if (!(e.getNewScreen() instanceof AbstractContainerScreen<?> next) || next.getMenu().containerId == 0) return;
        TradePayload p = ClientStatus.trade;
        if (p == null || !(next instanceof ContainerScreen s) || s.getMenu().containerId != p.containerId()) return;
        if (s.getMenu().getRowCount() != 6) return;
        ClientStatus.trade = null;
        var win = Minecraft.getInstance().getWindow();
        if (win.getGuiScaledWidth() < W || win.getGuiScaledHeight() < H + 8) return; // small window: vanilla chest fallback
        e.setNewScreen(new TradeScreen(s.getMenu(), s.getTitle(), p.data()));
    }

    @SubscribeEvent
    public static void respawned(ClientPlayerNetworkEvent.Clone e) { ClientStatus.trade = null; }
    @SubscribeEvent
    public static void left(ClientPlayerNetworkEvent.LoggingOut e) { ClientStatus.trade = null; }

    private TradeScreen(ChestMenu menu, Component title, CompoundTag data) {
        super(title);
        this.menu = menu;
        this.data = data;
        this.heard = data.getInt("said");
        this.partnerUuid = parseUuid(data.getString("partnerId"));
    }

    private static UUID parseUuid(String s) {
        try { return s == null || s.isEmpty() ? null : UUID.fromString(s); }
        catch (IllegalArgumentException e) { return null; }
    }

    @Override
    protected void init() {
        font = MenuFont.at(1);
    }

    @Override public ChestMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        TradePayload p = ClientStatus.trade;
        if (p != null && p.containerId() == menu.containerId) {
            ClientStatus.trade = null;
            data = p.data();
            if (partnerUuid == null) partnerUuid = parseUuid(data.getString("partnerId"));
            if (data.getInt("said") != heard) {
                heard = data.getInt("said");
                say = data.getString("say");
                saidAt = net.minecraft.Util.getMillis();
            }
        }
        if (minecraft.player == null || !minecraft.player.isAlive()) onClose();
    }

    @Override
    public void onClose() {
        if (minecraft.player != null) minecraft.player.closeContainer();
        else super.onClose();
    }

    @Override
    public void removed() {
        if (minecraft.player != null) menu.removed(minecraft.player);
    }

    /** Sends a button press directly on a display slot without touching the client's carried item. */
    private void pressButton(int slot, int button) {
        if (slot < 0 || minecraft.getConnection() == null) return;
        minecraft.getConnection().send(new ServerboundContainerClickPacket(
                menu.containerId, menu.getStateId(), slot, button, ClickType.PICKUP,
                menu.getCarried().copy(), new Int2ObjectOpenHashMap<>()));
        clickSound();
    }

    private void clickSlot(int slotId, int button, ClickType type) {
        if (minecraft.gameMode == null || minecraft.player == null) return;
        minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slotId, button, type, minecraft.player);
    }

    private void clickSound() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        }
    }

    // ---- Rendering ----

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.fill(0, 0, width, height, 0x60101014);
        hits.clear();
        slotBoxes.clear();
        noteTip = null;
        noteTipColor = 0;
        itemTip = ItemStack.EMPTY;

        int x = (width - W) / 2, y = (height - H - 6) / 2;
        String partner = data.getString("partner");
        boolean myAccept = data.getBoolean("myAccept");
        boolean theirAccept = data.getBoolean("theirAccept");
        boolean gift = data.getBoolean("gift");
        boolean purse = data.getBoolean("purse");
        long balance = data.getLong("balance");

        // Folder backdrop & shadow
        NeoplexScreen.shadow(g, x, y, W, H);
        NeoplexScreen.folder(g, x, y, W, H);

        // Header: partner face + TRADE title on left, balance pill on right
        int hx = x + 13;
        PlayerInfo info = partnerUuid != null && minecraft.getConnection() != null
                ? minecraft.getConnection().getPlayerInfo(partnerUuid) : null;
        if (info != null) {
            g.fill(hx - 1, y + 7, hx + 13, y + 21, CORAL_DARK);
            PlayerFaceRenderer.draw(g, info.getSkin(), hx, y + 8, 12);
            hx += 17;
        }
        String titleText = "TRADE WITH " + partner.toUpperCase(Locale.ROOT);
        int balLabelW = font.width((purse ? "Your Cash  " : "Your Bank  ") + PlexSign.of(balance)) + 16;
        int maxTitleW = W - (hx - x) - balLabelW - 20;
        blockyFit(g, titleText, hx, y + 10, WHITE, CORAL_DARK, maxTitleW);

        String balLabel = purse ? "Your Cash" : "Your Bank";
        String balVal = PlexSign.of(balance);
        int cx = x + W - 13 - balLabelW;
        NeoplexScreen.rounded(g, cx, y + 7, balLabelW, 16, CORAL_DARK);
        text(g, balLabel, cx + 8, y + 11, CORAL_LIGHT);
        text(g, balVal, cx + balLabelW - 8 - font.width(balVal), y + 11, WHITE);

        // Top Offer Pages
        int top = y + 26;
        int leftPageX = x + 9;
        int rightPageX = x + W - 9 - PAGE_W;
        paper(g, leftPageX, top, PAGE_W, OFFER_H);
        paper(g, rightPageX, top, PAGE_W, OFFER_H);
        g.fill(x + W / 2 - 1, top - 1, x + W / 2 + 1, top + OFFER_H + 1, CORAL_DEEP); // folder fold

        drawMyOffer(g, leftPageX, top, PAGE_W, myAccept, purse, mx, my);
        drawTheirOffer(g, rightPageX, top, PAGE_W, partner, theirAccept, gift, mx, my);

        // Bottom Cards: Player Inventory (left) & Trade Summary (right)
        int botY = top + OFFER_H + 5;
        int invX = x + 9;
        int sumX = invX + INV_W + 6;
        paper(g, invX, botY, INV_W, BOT_H);
        paper(g, sumX, botY, SUM_W, BOT_H);

        drawPlayerInventory(g, invX, botY, mx, my);
        drawSummary(g, sumX, botY, SUM_W, myAccept, theirAccept, gift, mx, my);

        // Bottom edge: Cancel Trade tab on left, toast note in center
        int ey = y + H - 9;
        int cancelW = edgeButton(g, x + 16, ey, "Cancel Trade", mx, my, () -> pressButton(CANCEL, 0));
        if (!say.isEmpty() && net.minecraft.Util.getMillis() - saidAt < 6000) {
            drawToast(g, x + 22 + cancelW, x + W - 16, ey);
        }

        // Carried item following the mouse cursor
        ItemStack carried = menu.getCarried();
        if (!carried.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 350);
            g.renderItem(carried, mx - 8, my - 8);
            g.renderItemDecorations(font, carried, mx - 8, my - 8, "");
            if (carried.getCount() > 1) LecternScreen.count(g, String.valueOf(carried.getCount()), mx - 8, my - 8);
            g.pose().popPose();
        } else if (!itemTip.isEmpty()) {
            g.renderTooltip(font, itemTip, mx, my);
        } else if (noteTip != null) {
            drawNoteTip(g, noteTip, noteTipColor, mx, my);
        }
    }

    private void drawMyOffer(GuiGraphics g, int px, int py, int pw, boolean accepted, boolean purse, int mx, int my) {
        heading(g, "YOUR OFFER", px + 8, py + 6);
        stampBadge(g, px + pw - 8, py + 4, accepted ? "ACCEPTED" : "EDITING", accepted ? GREEN : TAN_DARK, accepted ? WHITE : INK);

        // 4x4 real item slots
        int sx0 = px + 8, sy0 = py + 19;
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                int slotId = r * 9 + c;
                int sx = sx0 + c * SLOT, sy = sy0 + r * SLOT;
                drawSlot(g, sx, sy, slotId, true, mx, my);
            }
        }

        // Money controls column
        int cx = sx0 + 4 * SLOT + 8;
        int cw = px + pw - 8 - cx;
        long myMoney = data.getLong("myMoney");
        little(g, "PLEX OFFER", cx, py + 20, GREY);
        String amt = PlexSign.of(myMoney);
        text(g, cut(amt, cw), cx, py + 29, myMoney > 0 ? CORAL_TEXT : INK);

        // 2x2 money step buttons: +1, +8, +64, +512
        int bw = (cw - 4) / 2, bh = 16;
        String[] labels = {"+1", "+8", "+64", "+512"};
        for (int i = 0; i < 4; i++) {
            int bx = cx + (i % 2) * (bw + 4);
            int by = py + 43 + (i / 2) * (bh + 3);
            int slot = 36 + i;
            boolean hov = in(mx, my, bx, by, bw, bh);
            pillFace(g, bx, by, bw, bh, false, true, hov);
            text(g, labels[i], bx + (bw - font.width(labels[i])) / 2, by + 4, INK);
            hits.add(new Hit(bx, by, bw, bh, () -> pressButton(slot, 0), () -> pressButton(slot, 1)));
            if (hov) {
                noteTip = List.of(
                        labels[i] + " Plex",
                        "Left-click: add " + MONEY_STEPS[i],
                        "Right-click: remove " + MONEY_STEPS[i],
                        purse ? "Paid in cash from your purse" : "Paid from your bank"
                );
            }
        }

        // Estimated value link
        drawEstLine(g, "my", cx, py + 82, cw, mx, my);
    }

    private void drawTheirOffer(GuiGraphics g, int px, int py, int pw, String partner, boolean accepted, boolean gift, int mx, int my) {
        String label = partner.toUpperCase(Locale.ROOT);
        int badgeW = stampBadge(g, px + pw - 8, py + 4, accepted ? "ACCEPTED" : "WAITING", accepted ? GREEN : 0xFFE86A3E, WHITE);
        headingFit(g, label, px + 8, py + 6, pw - 20 - badgeW);

        // 4x4 read-only item slots
        int sx0 = px + 8, sy0 = py + 19;
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                int slotId = r * 9 + 5 + c;
                int sx = sx0 + c * SLOT, sy = sy0 + r * SLOT;
                drawSlot(g, sx, sy, slotId, false, mx, my);
            }
        }

        // Their money & status column
        int cx = sx0 + 4 * SLOT + 8;
        int cw = px + pw - 8 - cx;
        long theirMoney = data.getLong("theirMoney");
        little(g, "PLEX OFFER", cx, py + 20, GREY);
        String amt = PlexSign.of(theirMoney);
        text(g, cut(amt, cw), cx, py + 29, theirMoney > 0 ? CORAL_TEXT : INK);

        String status = accepted ? "Ready to finish the trade."
                : gift ? "One-sided offer (gift)."
                : "Still reviewing the offer.";
        int sy = py + 45;
        for (FormattedCharSequence line : font.split(Component.literal(status), cw)) {
            g.drawString(font, line, cx, sy, accepted ? GREEN : GREY, false);
            sy += 10;
        }

        drawEstLine(g, "their", cx, py + 82, cw, mx, my);
    }

    private void drawEstLine(GuiGraphics g, String prefix, int x, int y, int w, int mx, int my) {
        long val = data.getLong(prefix + "Value");
        boolean plus = data.getBoolean(prefix + "ValuePlus");
        String est = "Est. ~" + PlexSign.of(val) + (plus ? "+" : "");
        little(g, cut(est, w), x, y, GREY);
        if (in(mx, my, x, y - 2, w, 12)) {
            noteTip = breakdownLines(prefix);
        }
    }

    private List<String> breakdownLines(String prefix) {
        List<String> lines = new ArrayList<>();
        lines.add(prefix.equals("my") ? "Your Offer Value" : "Their Offer Value");
        var list = data.getList(prefix + "Lines", Tag.TAG_STRING);
        int max = Math.min(list.size(), 10);
        for (int i = 0; i < max; i++) lines.add(list.getString(i));
        if (list.size() > max) lines.add("…and " + (list.size() - max) + " more");
        lines.add("Gov. price guide — you set your own price.");
        return lines;
    }

    private void drawPlayerInventory(GuiGraphics g, int px, int py, int mx, int my) {
        little(g, "YOUR INVENTORY", px + 8, py + 4, GREY);
        int sx0 = px + (INV_W - 9 * SLOT) / 2;
        int sy0 = py + 13;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                drawSlot(g, sx0 + c * SLOT, sy0 + r * SLOT, 54 + r * 9 + c, true, mx, my);
            }
        }
        int hy = sy0 + 3 * SLOT + 3;
        for (int c = 0; c < 9; c++) {
            drawSlot(g, sx0 + c * SLOT, hy, 81 + c, true, mx, my);
        }
    }

    private void drawSummary(GuiGraphics g, int px, int py, int pw, boolean myAccept, boolean theirAccept, boolean gift, int mx, int my) {
        int x = px + 10, w = pw - 20;
        heading(g, "SUMMARY", x, py + 6);
        if (gift) {
            int gw = font.width("GIFT") + 10;
            NeoplexScreen.rounded(g, px + pw - 10 - gw, py + 4, gw, 12, CORAL);
            text(g, "GIFT", px + pw - 10 - gw + 5, py + 6, WHITE);
        }

        // Value comparison rows
        long myVal = data.getLong("myValue"), theirVal = data.getLong("theirValue");
        boolean myPlus = data.getBoolean("myValuePlus"), theirPlus = data.getBoolean("theirValuePlus");
        String myStr = "~" + PlexSign.of(myVal) + (myPlus ? "+" : "");
        String theirStr = "~" + PlexSign.of(theirVal) + (theirPlus ? "+" : "");

        int ry1 = py + 21;
        text(g, "Your Est. Value", x, ry1, GREY);
        text(g, myStr, x + w - font.width(myStr), ry1, INK);
        if (in(mx, my, x, ry1 - 1, w, 11)) noteTip = breakdownLines("my");

        int ry2 = py + 33;
        text(g, "Their Est. Value", x, ry2, GREY);
        text(g, theirStr, x + w - font.width(theirStr), ry2, INK);
        if (in(mx, my, x, ry2 - 1, w, 11)) noteTip = breakdownLines("their");

        g.fill(x, py + 46, x + w, py + 47, TAN);

        // Big Accept button
        int by = py + 52, bh = 21;
        boolean hov = in(mx, my, x, by, w, bh);
        String btnLabel = myAccept ? "Accepted — Click to Undo" : (gift ? "Accept Gift" : "Accept Trade");
        acceptFace(g, x, by, w, bh, myAccept, hov);
        text(g, btnLabel, x + (w - font.width(btnLabel)) / 2, by + 7, WHITE);
        hits.add(new Hit(x, by, w, bh, () -> pressButton(MY_ACCEPT, 0), () -> pressButton(MY_ACCEPT, 0)));

        String hint = myAccept && !theirAccept ? "Waiting for partner to accept"
                : !myAccept && theirAccept ? "Partner accepted — your turn"
                : "Any change clears both accepts";
        little(g, hint, x + (w - Math.round(font.width(hint) * 0.75f)) / 2, py + 78, GREY);
    }

    private void drawSlot(GuiGraphics g, int sx, int sy, int slotId, boolean interactive, int mx, int my) {
        boolean hov = in(mx, my, sx, sy, SLOT, SLOT);
        boolean dragged = interactive && dragStartSlot >= 0 && dragSlots.contains(slotId);
        g.fill(sx, sy, sx + SLOT, sy + SLOT, 0xFFD8C9B4);
        int bg = dragged ? 0xFFFFD9C9 : hov ? 0xFFFBEDE2 : (interactive ? 0xFFEFE5D6 : 0xFFEAE1D3);
        g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, bg);
        if (dragged || (hov && interactive)) g.renderOutline(sx, sy, SLOT, SLOT, CORAL);

        ItemStack st = slotId >= 0 && slotId < menu.slots.size() ? menu.slots.get(slotId).getItem() : ItemStack.EMPTY;
        if (!st.isEmpty()) {
            g.renderItem(st, sx + 1, sy + 1);
            g.renderItemDecorations(font, st, sx + 1, sy + 1, "");
            if (st.getCount() > 1) LecternScreen.count(g, String.valueOf(st.getCount()), sx + 1, sy + 1);
            if (hov && menu.getCarried().isEmpty()) itemTip = st;
        }
        slotBoxes.add(new SlotBox(sx, sy, slotId, interactive));
    }

    // ---- Drawing primitives matching NeoplexScreen / LecternScreen ----

    private void paper(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0xFFD9B8A6);
        g.fillGradient(x, y, x + w, y + h, 0xFFFCF8F1, 0xFFF5EEE2);
    }

    private void text(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, s, x, y, color, false);
    }

    private void little(GuiGraphics g, String s, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(MenuFont.at(0.75f), s, 0, 0, color, false);
        g.pose().popPose();
    }

    private void heading(GuiGraphics g, String s, int x, int y) {
        Component c = Component.literal(s).withStyle(st -> st.withFont(NeoplexScreen.BUNGEE));
        g.drawString(font, c, x, y, CORAL_TEXT, false);
    }

    private void headingFit(GuiGraphics g, String s, int x, int y, int maxW) {
        Component c = Component.literal(s).withStyle(st -> st.withFont(NeoplexScreen.BUNGEE));
        if (font.width(c) > maxW) c = Component.literal(cut(s, maxW));
        g.drawString(font, c, x, y, CORAL_TEXT, false);
    }

    private void blockyFit(GuiGraphics g, String s, int x, int y, int color, int shade, int maxW) {
        Component c = Component.literal(s).withStyle(st -> st.withFont(NeoplexScreen.BUNGEE));
        if (font.width(c) > maxW) c = Component.literal(cut(s, maxW));
        if (shade != 0) g.drawString(font, c, x + 1, y + 1, shade, false);
        g.drawString(font, c, x, y, color, false);
    }

    private int stampBadge(GuiGraphics g, int rightX, int y, String label, int bg, int fg) {
        int tw = Math.round(font.width(label) * 0.75f);
        int w = tw + 10;
        int x = rightX - w;
        NeoplexScreen.rounded(g, x, y, w, 12, bg);
        little(g, label, x + 5, y + 3, fg);
        return w;
    }

    private static void pillFace(GuiGraphics g, int x, int y, int w, int h, boolean on, boolean can, boolean hover) {
        if (!can) {
            NeoplexScreen.rounded(g, x, y, w, h, 0xFFE4D9C8);
            NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 2, 0xFFF1E9DC);
            return;
        }
        NeoplexScreen.rounded(g, x, y, w, h, on ? CORAL_DARK : TAN_DARK);
        NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 2, on ? CORAL_DEEP : TAN);
        NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 3, on ? (hover ? 0xFFF0713F : 0xFFE86A3E) : hover ? 0xFFFFECE2 : CREAM);
    }

    private static void acceptFace(GuiGraphics g, int x, int y, int w, int h, boolean accepted, boolean hover) {
        int edge = accepted ? 0xFF1E6236 : CORAL_DARK;
        int mid = accepted ? 0xFF267641 : CORAL_DEEP;
        int face = accepted ? (hover ? 0xFF369B58 : GREEN) : (hover ? 0xFFFF9A75 : CORAL);
        NeoplexScreen.rounded(g, x, y, w, h, edge);
        NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 2, mid);
        NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 3, face);
        g.fill(x + 3, y + 2, x + w - 3, y + 3, accepted ? 0xFF5DC480 : CORAL_LIGHT);
    }

    private int edgeButton(GuiGraphics g, int x, int y, String label, int mx, int my, Runnable act) {
        int w = font.width(label) + 22, h = 17;
        g.fill(x + 1, y + 3, x + w + 1, y + h + 2, 0x40281408);
        NeoplexScreen.rounded(g, x, y, w, h, CORAL_DARK);
        NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 3, in(mx, my, x, y, w, h) ? 0xFFFFECE2 : CREAM);
        text(g, label, x + 11, y + 4, INK);
        hits.add(new Hit(x, y, w, h, act, act));
        return w;
    }

    private void drawToast(GuiGraphics g, int from, int to, int y) {
        int maxW = Math.max(80, to - from - 16);
        List<FormattedCharSequence> lines = font.split(Component.literal(say), maxW);
        int n = Math.min(2, lines.size()), tw = 0;
        for (int i = 0; i < n; i++) tw = Math.max(tw, font.width(lines.get(i)));
        int w = tw + 16, h = 6 + 11 * n;
        int nx = from + (to - from - w) / 2, ny = Math.min(y, height - h - 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        NeoplexScreen.note(g, nx, ny, w, h, CORAL);
        for (int i = 0; i < n; i++) g.drawString(font, lines.get(i), nx + 9, ny + 4 + i * 11, INK, false);
        g.pose().popPose();
    }

    private void drawNoteTip(GuiGraphics g, List<String> lines, int stripe, int mx, int my) {
        int tw = 0, th = lines.size() * 10 + 6;
        for (String l : lines) tw = Math.max(tw, font.width(l));
        int tx = mx + 12, ty = Math.max(4, Math.min(my - 4, height - th - 6));
        if (tx + tw + 14 > width) tx = Math.max(4, mx - tw - 18);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        NeoplexScreen.note(g, tx - 2, ty - 3, tw + 14, th + 6, stripe == 0 ? CORAL : stripe);
        for (int i = 0; i < lines.size(); i++) {
            text(g, lines.get(i), tx + 7, ty + 3 + i * 10, i == 0 ? INK : GREY);
        }
        g.pose().popPose();
    }

    private String cut(String s, int w) {
        return font.width(s) <= w ? s : font.plainSubstrByWidth(s, Math.max(0, w - 5)) + "…";
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    // ---- Input handling ----

    private SlotBox hoveredSlot(double mx, double my) {
        for (SlotBox sb : slotBoxes) if (sb.at(mx, my)) return sb;
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        // Button hits (+1/+8/+64/+512, Accept, Cancel)
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!h.at(mx, my)) continue;
            if (button == 0 && h.left != null) { h.left.run(); return true; }
            if (button == 1 && h.right != null) { h.right.run(); return true; }
            return true;
        }

        // Interactive slots (your offer + player inventory)
        SlotBox sb = hoveredSlot(mx, my);
        if (sb != null && sb.interactive) {
            if (hasShiftDown()) {
                clickSlot(sb.slotId, button, ClickType.QUICK_MOVE);
                return true;
            }
            if (button == 2 && minecraft.player != null && minecraft.player.getAbilities().instabuild) {
                clickSlot(sb.slotId, 0, ClickType.CLONE);
                return true;
            }
            if (button == 0 || button == 1) {
                if (!menu.getCarried().isEmpty()) {
                    // Defer until release so left/right drag-split works naturally
                    dragStartSlot = sb.slotId;
                    dragButton = button;
                    dragSlots.clear();
                    dragSlots.add(sb.slotId);
                } else {
                    clickSlot(sb.slotId, button, ClickType.PICKUP);
                }
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragStartSlot >= 0 && button == dragButton && !menu.getCarried().isEmpty()) {
            SlotBox sb = hoveredSlot(mx, my);
            if (sb != null && sb.interactive && canDragInto(sb.slotId)) {
                dragSlots.add(sb.slotId);
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragStartSlot >= 0 && button == dragButton) {
            int start = dragStartSlot;
            int btn = dragButton;
            List<Integer> targets = new ArrayList<>(dragSlots);
            dragStartSlot = -1;
            dragButton = -1;
            dragSlots.clear();

            if (targets.size() <= 1 || menu.getCarried().isEmpty()) {
                clickSlot(start, btn, ClickType.PICKUP);
            } else {
                int type = btn == 0 ? 0 : 1; // 0 = even split, 1 = 1 per slot
                clickSlot(-999, type << 2, ClickType.QUICK_CRAFT);
                for (int slotId : targets) {
                    clickSlot(slotId, (type << 2) | 1, ClickType.QUICK_CRAFT);
                }
                clickSlot(-999, (type << 2) | 2, ClickType.QUICK_CRAFT);
            }
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    private boolean canDragInto(int slotId) {
        ItemStack carried = menu.getCarried();
        if (carried.isEmpty() || slotId < 0 || slotId >= menu.slots.size()) return false;
        ItemStack existing = menu.slots.get(slotId).getItem();
        return existing.isEmpty() || ItemStack.isSameItemSameComponents(existing, carried);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }

        // Number key hotbar swap & Q drop on hovered real slot
        double mx = minecraft.mouseHandler.xpos() * width / Math.max(1, minecraft.getWindow().getScreenWidth());
        double my = minecraft.mouseHandler.ypos() * height / Math.max(1, minecraft.getWindow().getScreenHeight());
        SlotBox sb = hoveredSlot(mx, my);
        if (sb != null && sb.interactive) {
            for (int i = 0; i < 9; i++) {
                if (minecraft.options.keyHotbarSlots[i].matches(key, scan)) {
                    clickSlot(sb.slotId, i, ClickType.SWAP);
                    return true;
                }
            }
            if (minecraft.options.keyDrop.matches(key, scan) && sb.slotId < menu.slots.size() && menu.slots.get(sb.slotId).hasItem()) {
                clickSlot(sb.slotId, hasControlDown() ? 1 : 0, ClickType.THROW);
                return true;
            }
        }
        return super.keyPressed(key, scan, mods);
    }
}

package dev.neoplex.core.client;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.LecternPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A market counter or a bank as an open book: two pages in the Neoplex folder, straight and in the middle of the screen.
 * It stands in for the chest the server opened (see LecternPayload) and presses that chest's slots, so every price,
 * limit and payment is still the server's.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class LecternScreen extends Screen implements MenuAccess<ChestMenu> {
    private static final int W = 396, H = 206, PAGE_W = 186, PAGE_H = 164, ROW = 19;
    private static final int CORAL = NeoplexScreen.CORAL, INK = NeoplexScreen.INK, GREY = NeoplexScreen.GREY, DIM = NeoplexScreen.DIM, WHITE = NeoplexScreen.WHITE,
            CORAL_DARK = NeoplexScreen.CORAL_DARK, GREEN = NeoplexScreen.STAMP_GREEN, RED = NeoplexScreen.STAMP_RED;
    static boolean tiles; // TEMPORARY: the goods as tiles instead of a list, for the pictures

    private final ChestMenu menu;
    private CompoundTag data;
    private int seen, heard, scroll, maxScroll;
    private String good = "";      // the picked thing to buy
    private int stack = -1;        // the picked stack to sell: its place in offers
    private boolean asking;        // Take Book: are you sure?
    private String say = "";
    private long saidAt;
    private List<Component> tip;

    private record Hit(int x, int y, int w, int h, Runnable act) {
        boolean at(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }
    private final List<Hit> hits = new ArrayList<>();

    /** The server says what the next chest shows just before opening it: then this screen takes its place. */
    @SubscribeEvent
    public static void opening(ScreenEvent.Opening e) {
        LecternPayload p = ClientStatus.lectern;
        if (p == null || !(e.getNewScreen() instanceof ContainerScreen s) || s.getMenu().containerId != p.containerId()) return;
        var win = net.minecraft.client.Minecraft.getInstance().getWindow();
        if (win.getGuiScaledWidth() < W || win.getGuiScaledHeight() < H + 12) return; // no room: the plain chest still works
        e.setNewScreen(new LecternScreen(s.getMenu(), s.getTitle(), p.data()));
    }

    private LecternScreen(ChestMenu menu, Component title, CompoundTag data) {
        super(title);
        this.menu = menu;
        this.data = data;
        this.seen = ClientStatus.lecternVersion;
    }

    @Override public ChestMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        LecternPayload p = ClientStatus.lectern;
        if (seen != ClientStatus.lecternVersion && p != null && p.containerId() == menu.containerId) {
            seen = ClientStatus.lecternVersion;
            if (p.data().getInt("page") != data.getInt("page")) scroll = 0;
            data = p.data();
            if (data.getInt("said") != heard) { heard = data.getInt("said"); say = data.getString("say"); saidAt = net.minecraft.Util.getMillis(); }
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

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (asking && key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { asking = false; return true; }
        if (minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    /** Presses a slot of the chest behind this screen; the server answers with fresh numbers. */
    private void press(int slot, int button, ClickType type) {
        if (slot < 0 || minecraft.getConnection() == null) return;
        minecraft.getConnection().send(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), slot, button, type, ItemStack.EMPTY, new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>()));
    }

    // ---- Drawing ----

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.fill(0, 0, width, height, 0x60101014);
        hits.clear();
        tip = null;
        int x = (width - W) / 2, y = (height - H - 6) / 2; // the tabs on the bottom edge count too
        int px = asking ? -1 : mx, py = asking ? -1 : my;
        NeoplexScreen.shadow(g, x, y, W, H);
        NeoplexScreen.folder(g, x, y, W, H);
        boolean bank = data.getString("kind").equals("bank");
        int left = x + 9, right = x + W - 9 - PAGE_W, top = y + 28;
        blocky(g, data.getString("name"), x + 14, y + 13, WHITE, CORAL_DARK, 1);
        String money = plex(data.getLong("cash"));
        int cw = font.width("Your Cash  " + money) + 16, cx = x + W - 13 - cw;
        NeoplexScreen.rounded(g, cx, y + 9, cw, 16, CORAL_DARK);
        text(g, "Your Cash", cx + 8, y + 13, NeoplexScreen.CORAL_LIGHT);
        text(g, money, cx + cw - 8 - font.width(money), y + 13, WHITE);
        paper(g, left, top);
        paper(g, right, top);
        g.fill(x + W / 2 - 1, top - 1, x + W / 2 + 1, top + PAGE_H + 1, NeoplexScreen.CORAL_DEEP); // the fold
        if (bank) { account(g, left + 10, top + 8, PAGE_W - 20, px, py); coins(g, right + 10, top + 8, PAGE_W - 20, px, py); }
        else { buy(g, left + 10, top + 8, PAGE_W - 20, px, py); sell(g, right + 10, top + 8, PAGE_W - 20, px, py); }
        int ey = y + H - 9;
        if (data.getInt("take") >= 0) {
            int w = edge(g, x + 16, ey, "Take Book", true, px, py, () -> asking = true);
            if (px >= x + 16 && px < x + 16 + w && py >= ey && py < ey + 16) tip = List.of(Component.literal("Put it on any lectern to open again"));
        }
        int dw = edgeWidth("Done", false);
        edge(g, x + W - 16 - dw, ey, "Done", false, px, py, this::onClose);
        if (!say.isEmpty() && net.minecraft.Util.getMillis() - saidAt < 6000) said(g, x, ey);
        if (asking) ask(g, mx, my);
        else if (tip != null) note(g, mx, my);
    }

    /** Left page of a counter: what's for sale, and the picked thing's three buttons. */
    private void buy(GuiGraphics g, int x, int y, int w, int mx, int my) {
        heading(g, "Buy", x, y);
        var goods = data.getList("goods", Tag.TAG_COMPOUND);
        int pages = data.getInt("pages"), page = data.getInt("page");
        if (pages > 1) { // more than the chest's 36 slots hold: turn the page
            String t = (page + 1) + "/" + pages;
            int rx = x + 34, tw = font.width(t);
            if (page > 0) small(g, rx, y - 2, 12, "‹", mx, my, () -> press(45, 0, ClickType.PICKUP));
            text(g, t, rx + 16, y + 1, GREY);
            if (page + 1 < pages) small(g, rx + 20 + tw, y - 2, 12, "›", mx, my, () -> press(53, 0, ClickType.PICKUP));
        }
        if (!tiles && !goods.isEmpty()) {
            text(g, "Left", x + w - 46 - font.width("Left"), y + 1, DIM);
            text(g, "Each", x + w - 10 - font.width("Each"), y + 1, DIM);
        }
        int top = y + 14, foot = y + PAGE_H - 54, area = foot - top; // the list between the heading and the buttons
        CompoundTag picked = null;
        for (int i = 0; i < goods.size(); i++) if (goods.getCompound(i).getString("id").equals(good)) picked = goods.getCompound(i);
        if (picked == null && !goods.isEmpty()) { picked = goods.getCompound(0); good = picked.getString("id"); }
        if (goods.isEmpty()) wrap(g, data.getBoolean("sells") ? "The shelf is empty right now." : "This counter has no shelf yet.", x, top + 6, w, GREY);
        int cols = tiles ? 6 : 1, cw = tiles ? (w - 4) / cols : w - 6, rh = tiles ? 32 : ROW;
        int total = (goods.size() + cols - 1) / cols * rh;
        maxScroll = Math.max(0, total - area);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        g.enableScissor(x - 4, top, x + w + 4, foot);
        for (int i = 0; i < goods.size(); i++) {
            CompoundTag t = goods.getCompound(i);
            int gx = x + i % cols * cw, gy = top + i / cols * rh - scroll;
            if (gy + rh <= top || gy >= foot) continue;
            boolean on = t == picked, hover = my >= top && my < foot && in(mx, my, gx, gy, cw, rh);
            String id = t.getString("id");
            ItemStack st = item(id);
            String each = num(t.getLongArray("cost")[0]);
            if (on || hover) NeoplexScreen.rounded(g, gx - 3, gy, cw + (tiles ? 2 : 4), rh - 1, on ? 0xFFFFD9C9 : 0xFFFBEDE2);
            if (tiles) {
                g.renderItem(st, gx + (cw - 20) / 2, gy + 2);
                text(g, each, gx - 2 + (cw - font.width(each)) / 2, gy + 20, INK);
                if (hover) tip = List.of(st.getHoverName(), Component.literal(left(t)));
            } else {
                g.renderItem(st, gx, gy + 1);
                String l = t.getInt("left") < 0 ? "" : "×" + num(t.getInt("left"));
                int px = x + w - 10 - font.width(each), lx = x + w - 46 - font.width(l);
                text(g, each, px, gy + 5, INK);
                text(g, l, lx, gy + 5, DIM);
                text(g, cut(st.getHoverName().getString(), lx - gx - 26), gx + 21, gy + 5, on ? NeoplexScreen.CORAL_TEXT : INK);
            }
            hits.add(new Hit(gx - 3, Math.max(gy, top), cw + 3, Math.min(gy + rh, foot) - Math.max(gy, top), () -> good = id));
        }
        g.disableScissor();
        if (maxScroll > 0) { // a thin bar on the page's edge
            int bh = Math.max(12, area * area / total);
            g.fill(x + w + 1, top, x + w + 3, foot, 0xFFE9DDCB);
            g.fill(x + w + 1, top + (area - bh) * scroll / maxScroll, x + w + 3, top + (area - bh) * scroll / maxScroll + bh, CORAL);
        }
        if (picked == null) return;
        g.fill(x, foot + 2, x + w, foot + 3, NeoplexScreen.TAN);
        text(g, cut(item(good).getHoverName().getString(), w - 70), x, foot + 8, INK);
        String l = left(picked);
        text(g, l, x + w - font.width(l), foot + 8, GREY);
        int[] n = picked.getIntArray("n");
        long[] cost = picked.getLongArray("cost");
        int bw = (w - 8) / 3, slot = picked.getInt("slot");
        boolean afford = data.getLong("cash") >= cost[0];
        for (int k = 0; k < 3; k++) {
            if (k > 0 && n[k] <= n[k - 1]) continue; // fewer left, or less cash: the same button twice says nothing
            int button = k == 1 ? 1 : 0;
            ClickType type = k == 2 ? ClickType.QUICK_MOVE : ClickType.PICKUP;
            amount(g, x + k * (bw + 4), foot + 20, bw, "Buy " + n[k], font.width(plex(cost[k])) <= bw - 6 ? plex(cost[k]) : num(cost[k]), afford, mx, my, () -> press(slot, button, type));
        }
        if (!afford && in(mx, my, x, foot + 20, w, 24)) tip = List.of(Component.literal("Not enough cash"), Component.literal("Take coins out at a bank first"));
        else if (!picked.getString("extra").isEmpty() && in(mx, my, x, foot + 6, w, 12)) tip = List.of(Component.literal(picked.getString("extra")));
    }

    /** Right page of a counter: your own things, dimmed when this counter doesn't buy them, and what the picked stack brings. */
    private void sell(GuiGraphics g, int x, int y, int w, int mx, int my) {
        heading(g, "Sell", x, y);
        String state = !data.getBoolean("open") ? "Closed" : !data.getBoolean("buys") ? "Not Buying" : "Open";
        int sw = font.width(state) + 12;
        NeoplexScreen.rounded(g, x + w - sw, y - 2, sw, 13, state.equals("Open") ? GREEN : RED);
        text(g, state, x + w - sw + 6, y + 1, WHITE);
        var offers = data.getList("offers", Tag.TAG_COMPOUND);
        int first = menu.slots.size() - 36, sx = x + (w - 162) / 2, sy = y + 15;
        if (stack >= 0 && (stack >= offers.size() || !offers.getCompound(stack).contains("pay"))) stack = -1;
        if (stack < 0) for (int i = 0; i < offers.size() && stack < 0; i++) if (offers.getCompound(i).contains("pay")) stack = i;
        for (int i = 0; i < 36; i++) {
            int gx = sx + i % 9 * 18, gy = sy + i / 9 * 18 + (i >= 27 ? 4 : 0);
            ItemStack st = menu.slots.get(first + i).getItem();
            CompoundTag o = i < offers.size() ? offers.getCompound(i) : new CompoundTag();
            boolean sells = o.contains("pay") && !st.isEmpty(), hover = in(mx, my, gx, gy, 18, 18);
            g.fill(gx, gy, gx + 18, gy + 18, 0xFFD8C9B4);
            g.fill(gx + 1, gy + 1, gx + 17, gy + 17, i == stack && sells ? 0xFFFFD9C9 : hover && sells ? 0xFFFBEDE2 : 0xFFEFE5D6);
            if (i == stack && sells) g.renderOutline(gx, gy, 18, 18, CORAL);
            if (st.isEmpty()) continue;
            g.renderItem(st, gx + 1, gy + 1);
            g.renderItemDecorations(font, st, gx + 1, gy + 1);
            if (!sells) { g.pose().pushPose(); g.pose().translate(0, 0, 250); g.fill(gx + 1, gy + 1, gx + 17, gy + 17, 0xB8EFE5D6); g.pose().popPose(); }
            if (hover) tip = List.of(st.getHoverName(), Component.literal(sells ? st.getCount() + " for " + plex(o.getLong("pay")) : o.getString("why")));
            int k = i;
            if (sells) hits.add(new Hit(gx, gy, 18, 18, () -> { stack = k; if (hasShiftDown()) press(first + k, 0, ClickType.QUICK_MOVE); }));
        }
        int foot = y + PAGE_H - 54;
        text(g, "Faded things aren't bought here", x + (w - font.width("Faded things aren't bought here")) / 2, sy + 80, DIM);
        g.fill(x, foot + 2, x + w, foot + 3, NeoplexScreen.TAN);
        if (stack < 0) { wrap(g, data.getString("kind").equals("farm") ? "This market buys crops, food and drinks. You carry none." : "This market buys raw materials like ores, wood and drops. You carry none.", x, foot + 9, w, GREY); return; }
        ItemStack st = menu.slots.get(first + stack).getItem();
        long pay = offers.getCompound(stack).getLong("pay");
        text(g, cut(st.getHoverName().getString(), w - 60), x, foot + 8, INK);
        String each = st.isEmpty() ? "" : unit(pay / (double) st.getCount()) + " each";
        text(g, each, x + w - font.width(each), foot + 8, GREY);
        int slot = first + stack;
        boolean can = data.getBoolean("open") && data.getBoolean("buys");
        amount(g, x, foot + 20, w, "Sell " + st.getCount(), "Get " + plex(pay), can, mx, my, () -> press(slot, 0, ClickType.QUICK_MOVE));
    }

    /** Left page of a bank: what you have, putting coins in, debt, and which money pays first. */
    private void account(GuiGraphics g, int x, int y, int w, int mx, int my) {
        heading(g, "Your Account", x, y);
        String money = num(data.getLong("bank"));
        g.pose().pushPose();
        g.pose().translate(x, y + 18, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, money, 0, 0, INK, false);
        g.pose().popPose();
        text(g, "Plex", x + font.width(money) * 2 + 4, y + 25, GREY);
        long cash = data.getLong("cash"), debt = data.getLong("debt");
        int dep = data.getInt("deposit");
        if (dep >= 0) wide(g, x, y + 40, w, cash > 0 ? "Put In All Cash: " + num(cash) : "No Cash to Put In", cash > 0, mx, my, () -> press(dep, 0, ClickType.PICKUP));
        g.fill(x, y + 65, x + w, y + 66, NeoplexScreen.TAN);
        text(g, "Debt", x, y + 73, GREY);
        String d = debt == 0 ? "None" : plex(debt);
        text(g, d, x + w - font.width(d), y + 73, debt == 0 ? GREEN : RED);
        if (debt > 0) {
            int half = (w - 4) / 2;
            pill(g, x, y + 85, half, "Pay " + Math.min(64, debt), false, data.getLong("bank") > 0, mx, my, () -> press(data.getInt("pay64"), 0, ClickType.PICKUP));
            pill(g, x + half + 4, y + 85, half, "Pay All", false, data.getLong("bank") > 0, mx, my, () -> press(data.getInt("payAll"), 0, ClickType.PICKUP));
        } else text(g, "Debt never grows.", x, y + 88, DIM);
        g.fill(x, y + 107, x + w, y + 108, NeoplexScreen.TAN);
        text(g, "Pay Bills With", x, y + 115, GREY);
        int half = (w - 4) / 2;
        boolean cashFirst = data.getBoolean("cashFirst");
        Runnable flip = () -> press(data.getInt("order"), 0, ClickType.PICKUP);
        pill(g, x, y + 127, half, "Bank First", !cashFirst, true, mx, my, cashFirst ? flip : () -> {});
        pill(g, x + half + 4, y + 127, half, "Cash First", cashFirst, true, mx, my, cashFirst ? () -> {} : flip);
        if (in(mx, my, x, y + 112, w, 32)) tip = List.of(Component.literal("Fees, land, tax, fines and death costs"));
    }

    /** Right page of a bank: every coin with its worth, one or eight at a time. */
    private void coins(GuiGraphics g, int x, int y, int w, int mx, int my) {
        heading(g, "Take Out Coins", x, y);
        var coins = data.getList("coins", Tag.TAG_COMPOUND);
        double fee = data.getDouble("fee");
        if (fee > 0) { String t = Math.round(fee * 100) + "% Fee"; text(g, t, x + w - font.width(t), y + 1, RED); }
        if (coins.isEmpty()) { wrap(g, "This bank has no cash drawer, so coins can't be taken out here.", x, y + 20, w, GREY); return; }
        long bank = data.getLong("bank");
        for (int i = 0; i < coins.size(); i++) {
            CompoundTag c = coins.getCompound(i);
            int gy = y + 16 + i * 21, slot = c.getInt("slot");
            ItemStack st = item(c.getString("id"));
            boolean one = bank >= c.getLong("one"), eight = bank >= c.getLong("eight");
            g.renderItem(st, x, gy);
            text(g, st.getHoverName().getString(), x + 21, gy + 4, one ? INK : DIM);
            String v = num(c.getLong("value"));
            text(g, v, x + w - 68 - font.width(v), gy + 4, GREY);
            pill(g, x + w - 60, gy - 1, 28, "×1", false, one, mx, my, () -> press(slot, 0, ClickType.PICKUP));
            pill(g, x + w - 28, gy - 1, 28, "×8", false, eight, mx, my, () -> press(slot, 1, ClickType.PICKUP));
            if (in(mx, my, x + w - 60, gy - 1, 60, 17)) {
                boolean e = mx >= x + w - 30;
                long cost = c.getLong(e ? "eight" : "one");
                tip = List.of(Component.literal((e ? eight : one) ? "Takes " + plex(cost) + " from your bank" : "You need " + plex(cost) + " in your bank"));
            }
        }
    }

    /** Take the book? The one step that shuts the counter for everybody, so it asks first. */
    private void ask(GuiGraphics g, int mx, int my) {
        hits.clear();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, 0, width, height, 0x99000000);
        int w = 230, h = 92, x = (width - w) / 2, y = (height - h) / 2;
        NeoplexScreen.folder(g, x - 7, y - 7, w + 14, h + 14);
        g.fillGradient(x, y, x + w, y + h, 0xFFFCF8F1, 0xFFF5EEE2);
        blocky(g, "Take the Book?", x + 14, y + 14, INK, 0, 1);
        wrap(g, "Nobody can use " + data.getString("name") + " until the book is back on a lectern.", x + 14, y + 32, w - 28, GREY);
        int bw = 80;
        pill(g, x + w - 14 - bw, y + h - 26, bw, "Take It", true, true, mx, my, () -> { asking = false; press(data.getInt("take"), 0, ClickType.PICKUP); });
        pill(g, x + w - 20 - 2 * bw, y + h - 26, bw, "Cancel", false, true, mx, my, () -> asking = false);
        g.pose().popPose();
    }

    // ---- Small pieces ----

    private void paper(GuiGraphics g, int x, int y) {
        g.fill(x + 2, y + 2, x + PAGE_W + 2, y + PAGE_H + 2, 0xFFD9B8A6);
        g.fillGradient(x, y, x + PAGE_W, y + PAGE_H, 0xFFFCF8F1, 0xFFF5EEE2);
    }

    private void text(GuiGraphics g, String s, int x, int y, int color) { g.drawString(font, s, x, y, color, false); }

    private void blocky(GuiGraphics g, String s, int x, int y, int color, int shade, int scale) {
        Component c = Component.literal(s.toUpperCase(Locale.ROOT)).withStyle(st -> st.withFont(NeoplexScreen.BUNGEE));
        if (shade != 0) g.drawString(font, c, x + 1, y + 1, shade, false);
        g.drawString(font, c, x, y, color, false);
    }

    private void heading(GuiGraphics g, String s, int x, int y) { blocky(g, s, x, y, NeoplexScreen.CORAL_TEXT, 0, 1); }

    private void wrap(GuiGraphics g, String s, int x, int y, int w, int color) {
        for (FormattedCharSequence l : font.split(Component.literal(s), w)) { g.drawString(font, l, x, y, color, false); y += 11; }
    }

    /** A two-line button: how many, and what it costs or brings. */
    private void amount(GuiGraphics g, int x, int y, int w, String a, String b, boolean can, int mx, int my, Runnable act) {
        boolean hover = can && in(mx, my, x, y, w, 25);
        face(g, x, y, w, 25, can, can, hover);
        text(g, a, x + (w - font.width(a)) / 2, y + 4, can ? WHITE : DIM);
        text(g, b, x + (w - font.width(b)) / 2, y + 14, can ? 0xFFFFE9DF : DIM);
        if (can) hits.add(new Hit(x, y, w, 25, act));
    }

    private void wide(GuiGraphics g, int x, int y, int w, String s, boolean can, int mx, int my, Runnable act) {
        face(g, x, y, w, 18, can, can, can && in(mx, my, x, y, w, 18));
        text(g, s, x + (w - font.width(s)) / 2, y + 5, can ? WHITE : DIM);
        if (can) hits.add(new Hit(x, y, w, 18, act));
    }

    private void pill(GuiGraphics g, int x, int y, int w, String s, boolean on, boolean can, int mx, int my, Runnable act) {
        face(g, x, y, w, 17, on, can, can && in(mx, my, x, y, w, 17));
        text(g, s, x + (w - font.width(s)) / 2, y + 4, on ? WHITE : can ? INK : DIM);
        if (can) hits.add(new Hit(x, y, w, 17, act));
    }

    private void small(GuiGraphics g, int x, int y, int w, String s, int mx, int my, Runnable act) {
        face(g, x, y, w, 13, false, true, in(mx, my, x, y, w, 13));
        text(g, s, x + (w - font.width(s)) / 2, y + 2, INK);
        hits.add(new Hit(x, y, w, 13, act));
    }

    /** The Neoplex button face: coral for what counts, cream for the rest, flat when it can't be pressed. */
    private static void face(GuiGraphics g, int x, int y, int w, int h, boolean on, boolean can, boolean hover) {
        if (!can) { NeoplexScreen.rounded(g, x, y, w, h, 0xFFE4D9C8); NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 2, 0xFFF1E9DC); return; }
        NeoplexScreen.rounded(g, x, y, w, h, on ? CORAL_DARK : NeoplexScreen.TAN_DARK);
        NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 2, on ? NeoplexScreen.CORAL_DEEP : NeoplexScreen.TAN);
        NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 3, on ? (hover ? 0xFFF0713F : 0xFFE86A3E) : hover ? 0xFFFFECE2 : NeoplexScreen.CREAM);
    }

    private int edgeWidth(String s, boolean book) { return font.width(s) + (book ? 32 : 24); }

    /** A cream tab on the folder's bottom edge, as in the Neoplex menu. */
    private int edge(GuiGraphics g, int x, int y, String s, boolean book, int mx, int my, Runnable act) {
        int w = edgeWidth(s, book), h = 17;
        g.fill(x + 1, y + 3, x + w + 1, y + h + 2, 0x40281408);
        NeoplexScreen.rounded(g, x, y, w, h, CORAL_DARK);
        NeoplexScreen.rounded(g, x + 1, y + 1, w - 2, h - 3, in(mx, my, x, y, w, h) ? 0xFFFFECE2 : NeoplexScreen.CREAM);
        if (book) { // a little closed book
            g.fill(x + 8, y + 3, x + 18, y + 13, CORAL_DARK); g.fill(x + 9, y + 4, x + 17, y + 11, CORAL); g.fill(x + 9, y + 11, x + 17, y + 12, WHITE); g.fill(x + 10, y + 4, x + 11, y + 11, NeoplexScreen.CORAL_LIGHT);
        }
        text(g, s, x + (book ? 23 : 12), y + 4, INK);
        hits.add(new Hit(x, y, w, h, act));
        return w;
    }

    /** What the last press did, on a paper note between the two tabs. */
    private void said(GuiGraphics g, int x, int y) {
        String s = cut(say, W - 190);
        int w = font.width(s) + 16, nx = x + (W - w) / 2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        NeoplexScreen.note(g, nx, y, w, 17, CORAL);
        text(g, s, nx + 9, y + 4, INK);
        g.pose().popPose();
        if (!s.equals(say) && minecraft != null) { double mx = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth(), my = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
            if (in((int) mx, (int) my, nx, y, w, 17)) tip = List.of(Component.literal(say)); }
    }

    /** What the mouse is over, on a small paper note like the Neoplex menu's. */
    private void note(GuiGraphics g, int mx, int my) {
        int tw = 0, th = tip.size() * 10 + 6;
        for (Component l : tip) tw = Math.max(tw, font.width(l.getString()));
        int tx = mx + 12, ty = Math.max(4, Math.min(my - 4, height - th - 6));
        if (tx + tw + 14 > width) tx = Math.max(4, mx - tw - 18);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        NeoplexScreen.note(g, tx - 2, ty - 3, tw + 14, th + 6, CORAL);
        for (int i = 0; i < tip.size(); i++) text(g, tip.get(i).getString(), tx + 7, ty + 3 + i * 10, i == 0 ? INK : GREY);
        g.pose().popPose();
    }

    private String cut(String s, int w) { return font.width(s) <= w ? s : font.plainSubstrByWidth(s, w - 5) + "…"; }
    private static String left(CompoundTag t) { return t.getInt("left") < 0 ? "Never Runs Out" : num(t.getInt("left")) + " Left"; }
    private static String num(long n) { return String.format(Locale.ROOT, "%,d", n); }
    private static String plex(long n) { return num(n) + " Plex"; }
    private static String unit(double v) { return Math.abs(v - Math.rint(v)) < 0.005 ? num(Math.round(v)) : String.format(Locale.ROOT, v < 1 ? "%.2f" : "%.1f", v); }
    private static boolean in(int mx, int my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    private final java.util.Map<String, ItemStack> items = new java.util.HashMap<>();
    private ItemStack item(String id) {
        return items.computeIfAbsent(id, k -> { var rl = ResourceLocation.tryParse(k); return rl == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(rl)); });
    }

    // ---- Mouse ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!h.at(mx, my)) continue;
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
            h.act().run();
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (!asking) scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(dy * ROW)));
        return true;
    }
}

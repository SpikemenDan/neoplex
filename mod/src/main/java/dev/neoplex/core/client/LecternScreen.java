package dev.neoplex.core.client;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.market.CounterMenu;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.LecternPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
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
    private static final int W = 396, H = 206, PAGE_W = 186, PAGE_H = 164, ROW = 17, GOOD = 20, FOOT = 47, TABS = 17;
    private static final int CORAL = NeoplexScreen.CORAL, INK = NeoplexScreen.INK, GREY = NeoplexScreen.GREY, DIM = NeoplexScreen.DIM, WHITE = NeoplexScreen.WHITE,
            CORAL_DARK = NeoplexScreen.CORAL_DARK, GREEN = NeoplexScreen.STAMP_GREEN, RED = NeoplexScreen.STAMP_RED;

    private final ChestMenu menu;
    private CompoundTag data;
    private int heard, scroll, maxScroll;
    private String good = "";      // the picked thing to buy
    private int stack = -1;        // the picked stack to sell: its place in offers
    private ItemStack kind = ItemStack.EMPTY; // what was in it when it was picked, so a sold-out pick never becomes something else
    private boolean picked;
    private boolean asking;        // Take Book: are you sure?
    private String say = "";
    private long saidAt;
    private List<Component> tip;
    private boolean all;           // the All Items tab instead of the shop
    private MarketItems items;

    private record Hit(int x, int y, int w, int h, Runnable act) {
        boolean at(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }
    private final List<Hit> hits = new ArrayList<>();

    /**
     * The server says what the next chest shows just before opening it: then this screen takes its place. That counts for one
     * opening, whichever comes next, because the game uses the numbers of its chests again.
     */
    @SubscribeEvent
    public static void opening(ScreenEvent.Opening e) {
        if (!(e.getNewScreen() instanceof AbstractContainerScreen<?> next) || next.getMenu().containerId == 0) return; // 0 is the player's own inventory
        LecternPayload p = ClientStatus.lectern;
        ClientStatus.lectern = null;
        if (p == null || !(next instanceof ContainerScreen s) || s.getMenu().containerId != p.containerId()) return;
        if (s.getMenu().getRowCount() != (p.data().getString("kind").equals("bank") ? 3 : 6)) return; // not the bank's or market's chest
        var win = net.minecraft.client.Minecraft.getInstance().getWindow();
        if (win.getGuiScaledWidth() < W || win.getGuiScaledHeight() < H + 6 + TABS) return; // no room: the plain chest still works
        e.setNewScreen(new LecternScreen(s.getMenu(), s.getTitle(), p.data()));
    }

    /** After dying, changing dimension or leaving, the numbers start over. */
    @SubscribeEvent
    public static void respawned(ClientPlayerNetworkEvent.Clone e) { ClientStatus.lectern = null; }
    @SubscribeEvent
    public static void left(ClientPlayerNetworkEvent.LoggingOut e) { ClientStatus.lectern = null; }

    private LecternScreen(ChestMenu menu, Component title, CompoundTag data) {
        super(title);
        this.menu = menu;
        this.data = data;
    }

    @Override
    protected void init() {
        font = MenuFont.at(1);
        if (!data.getString("kind").equals("bank")) {
            if (items == null) items = new MarketItems(this, data.getString("kind").equals("farm") ? "farm" : "gov");
            items.init();
        }
    }

    @Override public ChestMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        LecternPayload p = ClientStatus.lectern;
        if (p != null && p.containerId() == menu.containerId) {
            ClientStatus.lectern = null;
            if (p.data().getInt("page") != data.getInt("page")) scroll = 0;
            data = p.data();
            if (data.getInt("said") != heard) { heard = data.getInt("said"); say = data.getString("say"); saidAt = net.minecraft.Util.getMillis(); }
        }
        if (all) items.tick();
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
        if (all && items.typing()) return items.key(key, scan, mods);
        if (minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) { return all && items.typing() ? items.type(c, mods) : super.charTyped(c, mods); }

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
        boolean bank = data.getString("kind").equals("bank");
        int up = bank ? 0 : TABS, x = (width - W) / 2, y = up + (height - H - 6 - up) / 2; // the tabs on both edges count too
        int px = asking ? -1 : mx, py = asking ? -1 : my;
        NeoplexScreen.shadow(g, x, y, W, H);
        if (!bank) {
            int tw = tab(g, x + 14, y, "Shop", !all, px, py, () -> { all = false; items.unfocus(); });
            tab(g, x + 17 + tw, y, "All Items", all, px, py, () -> all = true);
        }
        NeoplexScreen.folder(g, x, y, W, H);
        if (!bank) g.fill(x + (all ? 18 + tabWidth("Shop") : 15), y - 1, x + (all ? 16 + tabWidth("Shop") + tabWidth("All Items") : 13 + tabWidth("Shop")), y + 3, CORAL); // the open tab runs into the folder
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
        else if (all) { items.left(g, left + 10, top + 8, PAGE_W - 20, PAGE_H - 14, px, py); items.right(g, right + 10, top + 8, PAGE_W - 20, PAGE_H - 14, px, py); }
        else { buy(g, left + 10, top + 8, PAGE_W - 20, px, py); sell(g, right + 10, top + 8, PAGE_W - 20, px, py); }
        int ey = y + H - 9;
        if (data.getInt("take") >= 0) {
            edge(g, x + 16, ey, "Take Book", true, px, py, () -> asking = true);
        }
        int dw = edgeWidth("Done", false);
        edge(g, x + W - 16 - dw, ey, "Done", false, px, py, this::onClose);
        if (!say.isEmpty() && net.minecraft.Util.getMillis() - saidAt < 6000) said(g, x + 16 + (data.getInt("take") >= 0 ? edgeWidth("Take Book", true) + 6 : 0), x + W - 22 - dw, ey);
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
        if (!goods.isEmpty()) text(g, "Price", x + w - 10 - font.width("Price"), y + 1, DIM);
        int top = y + 14, foot = y + PAGE_H - FOOT, area = foot - top; // the list between the heading and the buttons
        CompoundTag picked = null;
        for (int i = 0; i < goods.size(); i++) if (goods.getCompound(i).getString("id").equals(good)) picked = goods.getCompound(i);
        if (picked == null && !goods.isEmpty()) { picked = goods.getCompound(0); good = picked.getString("id"); }
        if (goods.isEmpty()) wrap(g, data.getBoolean("sells") ? "Nothing in stock." : "This counter has no Stock chest yet.", x, top + 6, w, GREY);
        int total = goods.size() * GOOD;
        maxScroll = Math.max(0, total - area);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        g.enableScissor(x - 4, top, x + w + 4, foot);
        for (int i = 0; i < goods.size(); i++) {
            CompoundTag t = goods.getCompound(i);
            int gy = top + i * GOOD - scroll;
            if (gy + GOOD <= top || gy >= foot) continue;
            boolean on = t == picked, hover = my >= top && my < foot && in(mx, my, x, gy, w - 6, GOOD);
            String id = t.getString("id"), each = num(t.getLongArray("cost")[0]);
            int left = t.getInt("left"), ty = gy + (left < 0 ? 6 : 2); // what never runs out has no stock under its name
            ItemStack st = item(id);
            if (on || hover) NeoplexScreen.rounded(g, x - 3, gy, w - 2, GOOD, on ? 0xFFFFD9C9 : 0xFFFBEDE2);
            bundle(g, st, t.getInt("bundle"), x, gy + 2);
            text(g, each, x + w - 10 - font.width(each), gy + 6, INK);
            text(g, cut(st.getHoverName().getString(), w - 38 - font.width(each)), x + 21, ty, on ? NeoplexScreen.CORAL_TEXT : INK);
            if (left >= 0) little(g, stock(left, st), x + 21, gy + 12, GREY);
            hits.add(new Hit(x - 3, Math.max(gy, top), w - 3, Math.min(gy + GOOD, foot) - Math.max(gy, top), () -> good = id));
        }
        g.disableScissor();
        bar(g, x + w + 1, top, area, total, scroll, maxScroll);
        if (picked == null) return;
        g.fill(x, foot + 2, x + w, foot + 3, NeoplexScreen.TAN);
        text(g, cut(item(good).getHoverName().getString(), w), x, foot + 8, INK);
        int[] n = picked.getIntArray("n");
        long[] cost = picked.getLongArray("cost");
        int slot = picked.getInt("slot");
        boolean some = picked.getInt("left") < 0 || picked.getInt("left") >= picked.getInt("bundle"), afford = data.getLong("cash") >= cost[0];
        String below = data.getString("below"); // why this counter won't sell to the player, or nothing
        String note = !below.isEmpty() ? below : !some ? "Only " + stock(picked.getInt("left"), item(good)) + " left" : !afford ? "Not enough cash" : picked.getString("extra");
        amounts(g, x, foot + 20, w, "Buy ", n, cost, "Costs ", note, below.isEmpty() && some && afford, mx, my,
                k -> press(slot, k == 1 && n.length > 2 ? 1 : 0, k > 0 && k == n.length - 1 ? ClickType.QUICK_MOVE : ClickType.PICKUP));
    }

    /** A bundle, a few or a stack: buttons that say what they do, with the money shown when the mouse is on one. */
    private void amounts(GuiGraphics g, int x, int y, int w, String verb, int[] n, long[] money, String word, String note, boolean can, int mx, int my, java.util.function.IntConsumer act) {
        int shown = 0, at = 0;
        for (int k = 0; k < n.length; k++) if (k == 0 || n[k] > n[k - 1]) shown++; // fewer left, or less cash: the same button twice says nothing
        int bw = (w - 4 * (shown - 1)) / shown;
        for (int k = 0; k < n.length; k++) {
            if (k > 0 && n[k] <= n[k - 1]) continue;
            int which = k, bx = x + at++ * (bw + 4);
            wide(g, bx, y, bw, verb + n[k], can, mx, my, () -> act.accept(which));
            if (!in(mx, my, bx, y, bw, 18)) continue;
            Component line = Component.literal(word + plex(money[k]));
            tip = note.isEmpty() ? List.of(line) : List.of(line, Component.literal(note));
        }
    }

    private void pick(int first, int i) {
        stack = i;
        kind = menu.slots.get(first + i).getItem().copy();
        picked = true;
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
        if (!picked) for (int i = 0; i < Math.min(36, offers.size()) && !picked; i++) if (offers.getCompound(i).contains("pay")) pick(first, i);
        if (stack >= 0 && !ItemStack.isSameItemSameComponents(kind, menu.slots.get(first + stack).getItem())) { // sold or moved: on to the same thing elsewhere, or nothing
            stack = -1;
            for (int i = 0; i < 36 && stack < 0; i++) if (ItemStack.isSameItemSameComponents(kind, menu.slots.get(first + i).getItem())) stack = i;
        }
        for (int i = 0; i < 36; i++) {
            int gx = sx + i % 9 * 18, gy = sy + i / 9 * 18 + (i >= 27 ? 4 : 0);
            ItemStack st = menu.slots.get(first + i).getItem();
            CompoundTag o = i < offers.size() ? offers.getCompound(i) : new CompoundTag();
            boolean sells = o.contains("pay") && !st.isEmpty(), hover = in(mx, my, gx, gy, 18, 18);
            g.fill(gx, gy, gx + 18, gy + 18, 0xFFD8C9B4);
            g.fill(gx + 1, gy + 1, gx + 17, gy + 17, i == stack ? 0xFFFFD9C9 : hover && sells ? 0xFFFBEDE2 : 0xFFEFE5D6);
            if (i == stack) g.renderOutline(gx, gy, 18, 18, CORAL);
            if (st.isEmpty()) continue;
            g.renderItem(st, gx + 1, gy + 1);
            g.renderItemDecorations(font, st, gx + 1, gy + 1, ""); // its wear
            if (st.getCount() > 1) count(g, String.valueOf(st.getCount()), gx + 1, gy + 1);
            if (!sells) { g.pose().pushPose(); g.pose().translate(0, 0, 250); g.fill(gx + 1, gy + 1, gx + 17, gy + 17, 0xB8EFE5D6); g.pose().popPose(); }
            if (hover) tip = List.of(o.getInt("vintage") > 0 ? Component.literal(st.getHoverName().getString() + ", Vintage " + o.getInt("vintage")) : st.getHoverName(), Component.literal(sells ? units(o, 1) : o.getString("why")));
            int k = i;
            hits.add(new Hit(gx, gy, 18, 18, () -> { pick(first, k); if (sells && hasShiftDown()) press(first + k, 0, ClickType.QUICK_MOVE); }));
        }
        int foot = y + PAGE_H - FOOT;
        g.fill(x, foot + 2, x + w, foot + 3, NeoplexScreen.TAN);
        if (stack < 0) { if (!picked) wrap(g, "Nothing to sell here.", x, foot + 9, w, GREY); return; }
        CompoundTag offer = offers.getCompound(stack);
        String aged = offer.getInt("vintage") > 0 ? "Vintage " + offer.getInt("vintage") : "";
        text(g, cut(menu.slots.get(first + stack).getItem().getHoverName().getString(), w - (aged.isEmpty() ? 0 : font.width(aged) + 6)), x, foot + 8, INK);
        text(g, aged, x + w - font.width(aged), foot + 8, GREY);
        if (!offer.contains("pay")) { text(g, cut(offer.getString("why"), w), x, foot + 24, GREY); return; }
        int slot = first + stack;
        String why = !data.getBoolean("open") ? "The market is closed" : !data.getBoolean("buys") ? "This counter isn't buying" : "";
        int one = offer.getIntArray("n")[0], bw = (w - 4) / 2;
        for (int k = 0; k < 2; k++) {
            int bx = x + k * (bw + 4), send = k == 0 ? CounterMenu.SELL_ONE : CounterMenu.SELL_ALL;
            wide(g, bx, foot + 20, bw, k == 0 ? "Sell " + one : "Sell All", why.isEmpty(), mx, my, () -> press(slot, send, ClickType.CLONE));
            if (!in(mx, my, bx, foot + 20, bw, 18)) continue;
            Component line = Component.literal(units(offer, k * 2));
            tip = why.isEmpty() ? List.of(line) : List.of(line, Component.literal(why));
        }
    }

    /** "64 Units for 6 Plex": one of an offer's amounts (a bundle, the stack, everything) and what it brings. */
    private static String units(CompoundTag offer, int k) {
        int n = offer.getIntArray("n")[k];
        return num(n) + (n == 1 ? " Unit for " : " Units for ") + plex(offer.getLongArray("pay")[k]);
    }

    /** Left page of a bank: what you have (or how far below zero it is), putting coins in, and which money pays first. */
    private void account(GuiGraphics g, int x, int y, int w, int mx, int my) {
        heading(g, "Your Account", x, y);
        long balance = data.getLong("bank") - data.getLong("debt");
        String money = (balance < 0 ? "-" : "") + num(Math.abs(balance)) + dev.neoplex.core.rules.PlexSign.SIGN;
        g.pose().pushPose();
        g.pose().translate(x, y + 18, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(MenuFont.at(2), money, 0, 0, balance < 0 ? RED : INK, false);
        g.pose().popPose();
        text(g, "Plex", x + font.width(money) * 2 + 4, y + 25, GREY);
        long cash = data.getLong("cash");
        int dep = data.getInt("deposit");
        if (dep >= 0) wide(g, x, y + 40, w, cash > 0 ? "Put In All Cash: " + num(cash) : "No Cash to Put In", cash > 0, mx, my, () -> press(dep, 0, ClickType.PICKUP));
        g.fill(x, y + 65, x + w, y + 66, NeoplexScreen.TAN);
        text(g, "Pay Bills With", x, y + 73, GREY);
        int half = (w - 4) / 2;
        boolean cashFirst = data.getBoolean("cashFirst");
        Runnable flip = () -> press(data.getInt("order"), 0, ClickType.PICKUP);
        pill(g, x, y + 85, half, "Bank First", !cashFirst, true, mx, my, cashFirst ? flip : () -> {});
        pill(g, x + half + 4, y + 85, half, "Cash First", cashFirst, true, mx, my, cashFirst ? () -> {} : flip);
        if (in(mx, my, x, y + 70, w, 32)) tip = List.of(Component.literal("Fines and death costs"));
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

    /** An item with how many trade at once on its corner, like a stack: the price beside it is for that many. */
    void bundle(GuiGraphics g, ItemStack st, int n, int x, int y) {
        g.renderItem(st, x, y);
        if (n > 1) count(g, String.valueOf(n), x, y);
    }

    /** The number on a stack, with a dark edge all round: the game's own white one can't be read on light paper. */
    static void count(GuiGraphics g, String n, int x, int y) {
        var f = MenuFont.at(1);
        g.pose().pushPose();
        g.pose().translate(x + 17 - f.width(n), y + 9, 200);
        for (int i = 0; i < 9; i++) if (i != 4) {
            g.pose().pushPose();
            g.pose().translate((i % 3 - 1) * 0.5f, (i / 3 - 1) * 0.5f, 0);
            g.drawString(f, n, 0, 0, 0xFF2E2621, false);
            g.pose().popPose();
        }
        g.pose().translate(0, 0, 1);
        g.drawString(f, n, 0, 0, WHITE, false);
        g.pose().popPose();
    }

    net.minecraft.client.gui.Font font() { return font; }
    void hit(int x, int y, int w, int h, Runnable act) { hits.add(new Hit(x, y, w, h, act)); }
    void tip(String... lines) { tip = java.util.Arrays.stream(lines).map(l -> (Component) Component.literal(l)).toList(); }

    /** A thin scroll bar on the page's edge, only when there's more to see. */
    void bar(GuiGraphics g, int x, int top, int area, int total, int scroll, int max) {
        if (max <= 0) return;
        int bh = Math.max(12, area * area / total), by = top + (area - bh) * scroll / max;
        g.fill(x, top, x + 2, top + area, 0xFFE9DDCB);
        g.fill(x, by, x + 2, by + bh, CORAL);
    }

    private int tabWidth(String s) { return font.width(s) + 20; }

    /** A tab on the folder's top edge, like the Neoplex menu's. */
    private int tab(GuiGraphics g, int x, int y, String s, boolean on, int mx, int my, Runnable act) {
        int w = tabWidth(s), h = on ? TABS : TABS - 3, y0 = y - h;
        boolean hover = !on && in(mx, my, x, y0, w, h);
        NeoplexScreen.rounded(g, x, y0, w, h + 5, CORAL_DARK);
        NeoplexScreen.rounded(g, x + 1, y0 + 1, w - 2, h + 4, on ? CORAL : hover ? 0xFFF3A888 : NeoplexScreen.TAB_FACE);
        text(g, s, x + 10, y0 + (on ? 5 : 4), on ? WHITE : NeoplexScreen.TAB_TEXT);
        hits.add(new Hit(x, y0, w, h, act));
        return w;
    }

    private void paper(GuiGraphics g, int x, int y) {
        g.fill(x + 2, y + 2, x + PAGE_W + 2, y + PAGE_H + 2, 0xFFD9B8A6);
        g.fillGradient(x, y, x + PAGE_W, y + PAGE_H, 0xFFFCF8F1, 0xFFF5EEE2);
    }

    void text(GuiGraphics g, String s, int x, int y, int color) { g.drawString(font, s, x, y, color, false); }

    private void blocky(GuiGraphics g, String s, int x, int y, int color, int shade, int scale) {
        Component c = Component.literal(s.toUpperCase(Locale.ROOT)).withStyle(st -> st.withFont(NeoplexScreen.BUNGEE));
        if (shade != 0) g.drawString(font, c, x + 1, y + 1, shade, false);
        g.drawString(font, c, x, y, color, false);
    }

    private void heading(GuiGraphics g, String s, int x, int y) { blocky(g, s, x, y, NeoplexScreen.CORAL_TEXT, 0, 1); }

    private void wrap(GuiGraphics g, String s, int x, int y, int w, int color) {
        for (FormattedCharSequence l : font.split(Component.literal(s), w)) { g.drawString(font, l, x, y, color, false); y += 11; }
    }

    private void wide(GuiGraphics g, int x, int y, int w, String s, boolean can, int mx, int my, Runnable act) {
        face(g, x, y, w, 18, can, can, can && in(mx, my, x, y, w, 18));
        text(g, s, x + (w - font.width(s)) / 2, y + 5, can ? WHITE : DIM);
        if (can) hits.add(new Hit(x, y, w, 18, act));
    }

    void pill(GuiGraphics g, int x, int y, int w, String s, boolean on, boolean can, int mx, int my, Runnable act) {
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

    /** What the last press did, on a paper note between the two buttons, on two lines when it's long. */
    private void said(GuiGraphics g, int from, int to, int y) {
        List<FormattedCharSequence> lines = font.split(Component.literal(say), to - from - 16);
        int tw = 0, n = Math.min(2, lines.size()), h = 6 + 11 * n;
        for (int i = 0; i < n; i++) tw = Math.max(tw, font.width(lines.get(i)));
        int w = tw + 16, nx = from + (to - from - w) / 2, ny = Math.min(y, height - h - 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        NeoplexScreen.note(g, nx, ny, w, h, CORAL);
        for (int i = 0; i < n; i++) g.drawString(font, lines.get(i), nx + 9, ny + 4 + i * 11, INK, false);
        g.pose().popPose();
        if (lines.size() > n && minecraft != null) { double mx = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth(), my = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
            if (in((int) mx, (int) my, nx, ny, w, h)) tip = List.of(Component.literal(say)); }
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

    String cut(String s, int w) { return font.width(s) <= w ? s : font.plainSubstrByWidth(s, w - 5) + "…"; }
    static String num(long n) { return String.format(Locale.ROOT, "%,d", n); }
    /** "5 Stacks and 5 Units", by the item's own stack size. */
    static String stock(long n, ItemStack of) { return dev.neoplex.core.rules.StockMath.amount(n, of.getMaxStackSize()); }
    private static void little(GuiGraphics g, String s, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(MenuFont.at(0.75f), s, 0, 0, color, false);
        g.pose().popPose();
    }
    static String unit(double v) { return dev.neoplex.core.rules.StockMath.each(v); }
    private static String plex(long n) { return dev.neoplex.core.rules.PlexSign.of(n); }
    static boolean in(int mx, int my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    private final java.util.Map<String, ItemStack> icons = new java.util.HashMap<>();
    ItemStack item(String id) {
        return icons.computeIfAbsent(id, k -> { var rl = ResourceLocation.tryParse(k); return rl == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(rl)); });
    }

    // ---- Mouse ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return true;
        if (all && !asking) items.unfocus();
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
        if (all) { if (!asking) items.scroll(dy); return true; }
        if (!asking) scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(dy * ROW)));
        return true;
    }
}

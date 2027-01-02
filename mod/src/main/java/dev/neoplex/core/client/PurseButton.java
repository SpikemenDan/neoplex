package dev.neoplex.core.client;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.economy.NumismaticsEconomy;
import dev.neoplex.core.economy.PurseMath;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.PursePayload;
import dev.neoplex.core.rules.PlexSign;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * A small pouch next to the recipe book in the inventory. Clicking it opens a mini-inventory centered above the
 * inventory with one 18×18 square per coin (highest first, no 64 cap). Clicking or dragging coins onto the pouch or
 * panel puts them in (right-click for one), shift-clicking coins in your inventory puts them in while open, clicking
 * the panel header with an empty hand adds all loose coins, and clicking a coin slot takes coins out (left/shift =
 * stack of 64, right = 1).
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class PurseButton {
    static boolean open, pressedOnPurse;
    static final int SIZE = 12, SLOT = 18, GAP = 6, CARD_H = 38, SLOTS_Y = 15;

    private static boolean available() {
        var conn = Minecraft.getInstance().getConnection();
        return conn != null && conn.hasChannel(PursePayload.Take.TYPE) && ClientStatus.purse != null;
    }

    private static int[] button(InventoryScreen s) { return new int[] {s.getGuiLeft() + 128, s.getGuiTop() + 64}; }

    private static int[] card(InventoryScreen s) {
        int n = NumismaticsEconomy.COINS.size();
        int rowW = n * SLOT + Math.max(0, n - 1) * GAP;
        int w = Math.max(176, rowW + 16);
        return new int[] {s.getGuiLeft() + (176 - w) / 2, s.getGuiTop() - CARD_H - 6, w, CARD_H};
    }

    private static int slotX(int[] c, int count, int index) {
        int rowW = count * SLOT + Math.max(0, count - 1) * GAP;
        return c[0] + (c[2] - rowW) / 2 + index * (SLOT + GAP);
    }

    @SubscribeEvent
    public static void opened(ScreenEvent.Init.Post e) {
        if (e.getScreen() instanceof InventoryScreen && available()) PacketDistributor.sendToServer(new PursePayload.Take(-1, 0));
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post e) {
        if (!(e.getScreen() instanceof InventoryScreen s) || !available()) return;
        GuiGraphics g = e.getGuiGraphics();
        int mx = e.getMouseX(), my = e.getMouseY();
        int[] b = button(s);
        boolean hover = in(mx, my, b[0], b[1], SIZE, SIZE);
        pouch(g, b[0], b[1], hover || open);
        if (hover && !open) g.renderTooltip(Minecraft.getInstance().font, Component.literal("Purse"), mx, my);
        if (!open) return;
        int[] c = card(s);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        NeoplexScreen.panel(g, c[0], c[1], c[2], c[3]);
        var font = Minecraft.getInstance().font;
        List<Long> counts = ClientStatus.purse;
        List<String> ids = new ArrayList<>(NumismaticsEconomy.COINS.keySet());
        long total = 0;
        for (int i = 0; i < ids.size() && i < counts.size(); i++) total += counts.get(i) * NumismaticsEconomy.COINS.get(ids.get(i));
        g.drawString(font, "Purse", c[0] + 6, c[1] + 4, NeoplexScreen.GREY, false);
        String t = PlexSign.balance(String.format("%,d Plex", total));
        g.drawString(font, t, c[0] + c[2] - 6 - font.width(t), c[1] + 4, NeoplexScreen.INK, false);
        String tip = null;
        int sy = c[1] + SLOTS_Y;
        for (int i = 0; i < ids.size(); i++) {
            int sx = slotX(c, ids.size(), i);
            long n = i < counts.size() ? counts.get(i) : 0;
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(ids.get(i)));
            boolean over = in(mx, my, sx, sy, SLOT, SLOT);
            NeoplexScreen.slot(g, sx, sy);
            g.renderItem(new ItemStack(item), sx + 1, sy + 1);
            if (n <= 0 || over) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                if (n <= 0) g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x888B8B8B);
                if (over) g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x55FFFFFF);
                g.pose().popPose();
            }
            if (n > 0) {
                String label = PurseMath.formatCount(n);
                float fit = Math.min(1f, 16f / Math.max(1, font.width(label)));
                g.pose().pushPose();
                g.pose().translate(sx + 17 - font.width(label) * fit, sy + 17 - font.lineHeight * fit + 1, 250);
                g.pose().scale(fit, fit, 1);
                g.drawString(font, label, 0, 0, 0xFFFFFFFF, true);
                g.pose().popPose();
            }
            if (over) {
                String name = new ItemStack(item).getHoverName().getString();
                long worth = n * NumismaticsEconomy.COINS.get(ids.get(i));
                tip = String.format("%,d %s%s (%s)", n, name, n == 1 ? "" : "s", PlexSign.in(String.format("%,d Plex", worth)))
                        + (n > 0 ? ". Left-click: take 64 · Right-click: take 1." : ". Drop coins here or click header to add all.");
            }
        }
        g.pose().popPose();
        if (tip != null) g.renderTooltip(font, Component.literal(tip), mx, my);
    }

    private static boolean isCoin(ItemStack st) {
        return !st.isEmpty() && NumismaticsEconomy.COINS.containsKey(BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
    }

    private static boolean onPurse(InventoryScreen s, double mx, double my) {
        int[] b = button(s);
        if (in(mx, my, b[0], b[1], SIZE, SIZE)) return true;
        if (!open) return false;
        int[] c = card(s);
        return in(mx, my, c[0] - 4, c[1] - 4, c[2] + 8, c[3] + 8);
    }

    private static int slotAt(int[] c, double mx, double my) {
        int count = NumismaticsEconomy.COINS.size();
        int sy = c[1] + SLOTS_Y;
        for (int i = 0; i < count; i++) {
            int sx = slotX(c, count, i);
            if (in(mx, my, sx, sy, SLOT, SLOT)) return i;
        }
        return -1;
    }

    @SubscribeEvent
    public static void click(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!(e.getScreen() instanceof InventoryScreen s) || !available()) return;
        int btn = e.getButton();
        if (btn != 0 && btn != 1) return;
        double mx = e.getMouseX(), my = e.getMouseY();
        ItemStack held = s.getMenu().getCarried();
        if (isCoin(held) && onPurse(s, mx, my)) {
            pressedOnPurse = true;
            PacketDistributor.sendToServer(new PursePayload.Take(-3, btn == 1 ? 1 : 0));
            open = true;
            e.setCanceled(true);
            return;
        }
        pressedOnPurse = false;
        int[] b = button(s);
        if (btn == 0 && in(mx, my, b[0], b[1], SIZE, SIZE)) {
            open = !open;
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.4f, 0.6f));
            e.setCanceled(true);
            return;
        }
        if (!open) return;
        if (btn == 0 && Screen.hasShiftDown() && held.isEmpty()) {
            var slot = s.getSlotUnderMouse();
            var player = Minecraft.getInstance().player;
            if (slot != null && player != null && slot.container == player.getInventory() && isCoin(slot.getItem())) {
                PacketDistributor.sendToServer(new PursePayload.Take(-4, slot.index));
                e.setCanceled(true);
                return;
            }
        }
        int[] c = card(s);
        if (!in(mx, my, c[0] - 4, c[1] - 4, c[2] + 8, c[3] + 8)) return;
        e.setCanceled(true); // clicks on the card never reach the slots underneath
        int i = slotAt(c, mx, my);
        if (i >= 0) {
            PacketDistributor.sendToServer(new PursePayload.Take(i, btn == 1 ? 1 : 64));
        } else if (btn == 0) {
            PacketDistributor.sendToServer(new PursePayload.Take(-2, 0));
        }
    }

    @SubscribeEvent
    public static void release(ScreenEvent.MouseButtonReleased.Pre e) {
        if (pressedOnPurse) { pressedOnPurse = false; return; }
        if (!(e.getScreen() instanceof InventoryScreen s) || !available()) return;
        int btn = e.getButton();
        if (btn != 0 && btn != 1) return;
        ItemStack held = s.getMenu().getCarried();
        if (!isCoin(held) || !onPurse(s, e.getMouseX(), e.getMouseY())) return;
        PacketDistributor.sendToServer(new PursePayload.Take(-3, btn == 1 ? 1 : 0));
        open = true;
        e.setCanceled(true);
    }

    /** A little leather pouch with a coral drawstring. */
    static void pouch(GuiGraphics g, int x, int y, boolean lit) {
        int body = lit ? 0xFFB27A4E : 0xFF9A6840, dark = 0xFF5E3B22, tie = NeoplexScreen.CORAL;
        g.fill(x + 3, y + 1, x + 9, y + 3, dark);      // neck
        g.fill(x + 4, y + 1, x + 8, y + 2, body);
        g.fill(x + 2, y + 3, x + 10, y + 4, tie);      // drawstring
        g.fill(x + 1, y + 4, x + 11, y + 11, dark);    // outline
        g.fill(x, y + 6, x + 12, y + 10, dark);
        g.fill(x + 2, y + 5, x + 10, y + 10, body);
        g.fill(x + 1, y + 6, x + 11, y + 9, body);
        g.fill(x + 3, y + 5, x + 5, y + 7, 0x55FFFFFF); // shine
        g.fill(x + 5, y + 7, x + 7, y + 9, 0xFFF2C14E); // coin peeking out
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    private PurseButton() {}
}

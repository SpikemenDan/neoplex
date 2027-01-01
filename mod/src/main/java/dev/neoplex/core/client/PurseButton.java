package dev.neoplex.core.client;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.economy.NumismaticsEconomy;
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
 * A small pouch next to the recipe book in the inventory. Clicking it shows a little card with the purse's total and
 * every coin from biggest to smallest. Clicking or dragging coins onto the pouch or card puts them in (right-click for
 * one), shift-clicking coins in your inventory puts them in while open, clicking the card with an empty hand adds all
 * loose coins, and shift-clicking a coin on the card takes a stack out.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class PurseButton {
    static boolean open, pressedOnPurse;
    static final int SIZE = 12, CELL = 28, CARD_H = 34;

    private static boolean available() {
        var conn = Minecraft.getInstance().getConnection();
        return conn != null && conn.hasChannel(PursePayload.Take.TYPE) && ClientStatus.purse != null;
    }

    private static int[] button(InventoryScreen s) { return new int[] {s.getGuiLeft() + 128, s.getGuiTop() + 64}; }

    private static int[] card(InventoryScreen s) {
        List<String> ids = new ArrayList<>(NumismaticsEconomy.COINS.keySet());
        int w = 8 + ids.size() * CELL;
        return new int[] {s.getGuiLeft() + (176 - w) / 2, s.getGuiTop() - CARD_H - 4, w, CARD_H};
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
        g.drawString(font, "Purse", c[0] + 5, c[1] + 4, NeoplexScreen.GREY, false);
        String t = PlexSign.balance(String.format("%,d Plex", total));
        g.drawString(font, t, c[0] + c[2] - 5 - font.width(t), c[1] + 4, NeoplexScreen.INK, false);
        String tip = null;
        for (int i = 0; i < ids.size(); i++) {
            int x = c[0] + 4 + i * CELL, y = c[1] + 15;
            long n = i < counts.size() ? counts.get(i) : 0;
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(ids.get(i)));
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.renderItem(new ItemStack(item), 0, 0);
            g.pose().popPose();
            String label = n > 999 ? (n / 1000) + "k" : "" + n;
            float fit = Math.min(1, (CELL - 14f) / font.width(label)); // a long count shrinks instead of touching the next coin
            g.pose().pushPose();
            g.pose().translate(x + 13, y + 3 + 4 * (1 - fit), 0);
            g.pose().scale(fit, fit, 1);
            g.drawString(font, label, 0, 0, n > 0 ? NeoplexScreen.INK : NeoplexScreen.DIM, false);
            g.pose().popPose();
            if (in(mx, my, x, y, CELL - 2, 13)) {
                String name = new ItemStack(item).getHoverName().getString();
                tip = n + " " + name + (n == 1 ? "" : "s") + ", worth " + PlexSign.in(String.format("%,d Plex", n * NumismaticsEconomy.COINS.get(ids.get(i))))
                        + ". Drop coins here, click to add all, or shift-click coins in your inventory" + (n > 0 ? ". Shift-click here to take a stack out." : ".");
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
        if (btn != 0) return;
        int[] b = button(s);
        if (in(mx, my, b[0], b[1], SIZE, SIZE)) {
            open = !open;
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.4f, 0.6f));
            e.setCanceled(true);
            return;
        }
        if (!open) return;
        if (Screen.hasShiftDown() && held.isEmpty()) {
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
        if (!Screen.hasShiftDown()) { PacketDistributor.sendToServer(new PursePayload.Take(-2, 0)); return; }
        int i = (int) ((mx - c[0] - 4) / CELL);
        if (my >= c[1] + 15 && i >= 0 && i < NumismaticsEconomy.COINS.size()) PacketDistributor.sendToServer(new PursePayload.Take(i, 64));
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

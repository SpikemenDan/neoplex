package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.gui.RecruitInventoryScreen;
import com.talhanation.recruits.entities.AbstractRecruitEntity;
import dev.neoplex.core.mixin.recruits.SlotAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One recruit's screen as a single panel: behavior and mounts on the left, the recruit and both inventories in the
 * middle, orders and settings on the right. Positions are relative to the middle part, which keeps the mod's size.
 */
public final class RecruitLayout {
    private static final int MIDDLE = 176, HEIGHT = 222, PAD = 7, ROW = 20, BUTTON_HEIGHT = 18, FIRST = 18, SECOND = 134;
    private static final List<String> BEHAVIORS = List.of("neutral", "aggressive", "raid", "passive"); // by state number
    private static final List<String> ORDERS = List.of("wander", "follow", "holdPos", "backToPos", "holdMyPos");

    private static final Map<String, AbstractWidget> buttons = new HashMap<>();

    private RecruitLayout() {}

    private static int side(int screenWidth) {
        return Mth.clamp((screenWidth - MIDDLE) / 2 - 2 * PAD - 2, 60, 108);
    }

    public static Rect2i panel(RecruitInventoryScreen s) {
        int side = side(s.width) + 2 * PAD;
        return new Rect2i(s.getGuiLeft() - side, s.getGuiTop(), MIDDLE + 2 * side, HEIGHT);
    }

    /** Runs after the mod has made its buttons. */
    public static void apply(RecruitInventoryScreen s) {
        buttons.clear();
        for (GuiEventListener child : s.children()) {
            if (!(child instanceof AbstractWidget w)) continue;
            String key = RecruitsLook.key(w.getMessage());
            buttons.put(key.startsWith("gui.recruits.") ? key.substring(key.lastIndexOf('.') + 1) : key, w);
        }
        AbstractWidget more = buttons.remove("..."), listen = buttons.remove("<"), listenToo = buttons.remove(">");
        buttons.values().forEach(w -> w.setMessage(RecruitsLook.label(w.getMessage())));
        if (more != null) {
            more.setMessage(Component.literal("More"));
            buttons.put("more", more);
        }
        if (listen != null) buttons.put("listen", listen);
        if (listenToo != null) listenToo.visible = false; // both arrows do the same, so one button is enough

        int w = side(s.width), left = s.getGuiLeft() - PAD - w, right = s.getGuiLeft() + MIDDLE + PAD, top = s.getGuiTop();
        column(left, top + FIRST, w, "passive", "neutral", "aggressive", "raid", "clearTargets");
        column(left, top + SECOND, w, "mount", "backToMount", "dismount");
        column(right, top + FIRST, w, "follow", "wander", "holdPos", "holdMyPos", "backToPos");
        column(right, top + SECOND, w, "listen", "promote", "special", "clearUpkeep", "more");

        // The recruit's own slots: 0-3 armor (stays), 4 off hand, 5 main hand, 6-14 its pack.
        AbstractRecruitEntity recruit = s.getMenu().getRecruit();
        for (Slot slot : s.getMenu().slots) {
            if (slot.container != recruit.getInventory()) continue;
            int i = slot.getContainerSlot();
            if (i == 5) move(slot, 89, 18);
            else if (i == 4) move(slot, 89, 36);
            else if (i >= 6 && i < 15) move(slot, 116 + (i - 6) % 3 * 18, 18 + (i - 6) / 3 * 18);
        }
    }

    private static void column(int x, int y, int width, String... names) {
        for (String name : names) {
            AbstractWidget w = buttons.get(name);
            if (w == null) continue;
            w.setX(x);
            w.setY(y);
            w.setWidth(width);
            w.setHeight(BUTTON_HEIGHT);
            y += ROW;
        }
    }

    private static void move(Slot slot, int x, int y) {
        ((SlotAccessor) slot).neoplex$setX(x);
        ((SlotAccessor) slot).neoplex$setY(y);
    }

    /** The panel, everything on it that isn't a button or an item, and the marks on the current orders. */
    public static void draw(GuiGraphics g, RecruitInventoryScreen s, AbstractWidget group, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        AbstractRecruitEntity recruit = s.getMenu().getRecruit();
        int x = s.getGuiLeft(), y = s.getGuiTop();
        Rect2i panel = panel(s);
        RecruitsLook.box(g, panel.getX(), panel.getY(), panel.getWidth(), panel.getHeight(), RecruitsLook.PANEL, RecruitsLook.EDGE);
        g.fill(x, y + 6, x + 1, y + HEIGHT - 6, RecruitsLook.FIELD_EDGE);
        g.fill(x + MIDDLE - 1, y + 6, x + MIDDLE, y + HEIGHT - 6, RecruitsLook.FIELD_EDGE);

        int left = panel.getX() + PAD, right = x + MIDDLE + PAD, follow = recruit.getFollowState();
        heading(g, font, "Behavior", left, y + 6);
        heading(g, font, "Mount", left, y + SECOND - 12);
        heading(g, font, follow == 5 ? "Orders: Protecting" : follow == 6 ? "Orders: Working" : "Orders", right, y + 6);
        heading(g, font, "Recruit", right, y + SECOND - 12);
        pick(BEHAVIORS, recruit.getState());
        pick(ORDERS, follow);
        AbstractWidget listen = buttons.get("listen");
        if (listen != null) {
            listen.setMessage(Component.literal(recruit.getListen() ? "Listening: On" : "Listening: Off"));
            if (recruit.getListen()) RecruitsLook.picked.add(listen);
        }

        String kind = recruit.getType().getDescription().getString(), name = recruit.getDisplayName().getString();
        int room = MIDDLE - 16;
        if (!kind.equals(name)) {
            room -= font.width(kind) + 6;
            g.drawString(font, kind, x + MIDDLE - 8 - font.width(kind), y + 6, RecruitsLook.DIM, false);
        }
        g.drawString(font, font.plainSubstrByWidth(name, room), x + 8, y + 6, 0xFFFFFFFF, false);

        RecruitsLook.box(g, x + 25, y + 17, 57, 72, RecruitsLook.FIELD, RecruitsLook.FIELD_EDGE);
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 26, y + 18, x + 81, y + 88, 30, 0.0625F, mouseX, mouseY, recruit);
        for (Slot slot : s.getMenu().slots)
            RecruitsLook.box(g, x + slot.x - 1, y + slot.y - 1, 18, 18, RecruitsLook.FIELD, RecruitsLook.FIELD_EDGE);

        if (group != null) { // the mod makes it a moment later, and forgets it when the window changes size
            group.setX(x + 89);
            group.setY(y + 76);
            group.setWidth(80);
            if (group.visible) g.renderOutline(x + 88, y + 75, 82, 14, RecruitsLook.EDGE);
        }

        stat(g, font, "Health", Mth.ceil(recruit.getHealth()) + "/" + Mth.ceil(recruit.getMaxHealth()), x + 8, y + 94);
        stat(g, font, "Hunger", Mth.ceil(recruit.getHunger()) + "%", x + 8, y + 104);
        stat(g, font, "Morale", Mth.ceil(recruit.getMorale()) + "%", x + 8, y + 114);
        stat(g, font, "Level", recruit.getXpLevel() + "", x + 93, y + 94);
        stat(g, font, "XP", recruit.getXp() + "", x + 93, y + 104);
        stat(g, font, "Kills", recruit.getKills() + "", x + 93, y + 114);
        g.drawString(font, "Your Inventory", x + 8, y + 129, RecruitsLook.DIM, false);
    }

    private static void heading(GuiGraphics g, Font font, String text, int x, int y) {
        g.drawString(font, text, x, y, RecruitsLook.CORAL, false);
    }

    private static void stat(GuiGraphics g, Font font, String name, String value, int x, int y) {
        g.drawString(font, name, x, y, RecruitsLook.DIM, false);
        g.drawString(font, value, x + 75 - font.width(value), y, 0xFFFFFFFF, false);
    }

    private static void pick(List<String> names, int state) {
        AbstractWidget w = state >= 0 && state < names.size() ? buttons.get(names.get(state)) : null;
        if (w != null) RecruitsLook.picked.add(w);
    }
}

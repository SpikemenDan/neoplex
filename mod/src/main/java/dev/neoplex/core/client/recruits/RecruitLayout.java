package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.gui.RecruitInventoryScreen;
import com.talhanation.recruits.entities.AbstractRecruitEntity;
import dev.neoplex.core.mixin.recruits.SlotAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One recruit's screen as a single panel: behavior and mounts on the left, the recruit and both inventories in the
 * middle, orders and settings on the right. Positions are relative to the middle part, which keeps the mod's size.
 */
public final class RecruitLayout {
    private static final int MIDDLE = 176, HEIGHT = 222, PAD = 7, RISE = 8, STAT = 80, SHORT_STAT = 72, ROW = 20, BUTTON_HEIGHT = 18, FIRST = 18, SECOND = 134;
    private static final List<String> BEHAVIORS = List.of("neutral", "aggressive", "raid", "passive"); // by state number
    private static final List<String> ORDERS = List.of("wander", "follow", "holdPos", "backToPos", "holdMyPos");

    private static final Map<String, AbstractWidget> buttons = new HashMap<>();

    private RecruitLayout() {}

    private static int side(int screenWidth) {
        return Mth.clamp((screenWidth - MIDDLE) / 2 - 2 * PAD - 2, 60, 108);
    }

    public static Rect2i panel(RecruitInventoryScreen s) {
        int side = side(s.width) + 2 * PAD;
        return new Rect2i(s.getGuiLeft() - side, s.getGuiTop() - RISE, MIDDLE + 2 * side, HEIGHT + RISE);
    }

    /** Runs after the mod has made its buttons. */
    public static void apply(RecruitInventoryScreen s) {
        buttons.clear();
        OpenField.clearTints();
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
        column(left, top + FIRST, w, OpenField.RED, "passive", "neutral", "aggressive", "raid", "clearTargets");
        column(left, top + SECOND, w, OpenField.GOLD, "mount", "backToMount", "dismount");
        column(right, top + FIRST, w, OpenField.BLUE, "follow", "wander", "holdPos", "holdMyPos", "backToPos");
        column(right, top + SECOND, w, OpenField.GREEN, "listen", "promote", "special", "clearUpkeep", "more");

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

    private static void column(int x, int y, int width, int color, String... names) {
        for (String name : names) {
            AbstractWidget w = buttons.get(name);
            if (w == null) continue;
            w.setX(x);
            w.setY(y);
            w.setWidth(width);
            w.setHeight(BUTTON_HEIGHT);
            OpenField.tint(w, color);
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
        OpenField.panel(g, panel.getX(), panel.getY(), panel.getWidth(), panel.getHeight());
        g.fill(x, y + 18, x + 1, y + HEIGHT - 6, RecruitsLook.FIELD_EDGE);
        g.fill(x + MIDDLE - 1, y + 18, x + MIDDLE, y + HEIGHT - 6, RecruitsLook.FIELD_EDGE);

        int left = panel.getX() + PAD, right = x + MIDDLE + PAD, follow = recruit.getFollowState();
        OpenField.heading(g, font, Items.IRON_SWORD, "Behavior", left, y - 1);
        OpenField.heading(g, font, Items.SADDLE, "Mount", left, y + SECOND - 12);
        OpenField.heading(g, font, Items.COMPASS, follow == 5 ? "Orders: Protecting" : follow == 6 ? "Orders: Working" : "Orders", right, y - 1);
        OpenField.heading(g, font, Items.WRITABLE_BOOK, "Recruit", right, y + SECOND - 12);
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
            g.drawString(font, kind, x + MIDDLE - 8 - font.width(kind), y - 1, OpenField.ON_CORAL, false);
        }
        g.drawString(font, font.plainSubstrByWidth(name, room), x + 8, y - 1, 0xFFFFFFFF, false);

        OpenField.field(g, x + 25, y + 17, 57, 72);
        RecruitsLook.portrait(g, x + 26, y + 18, x + 81, y + 88, 30, mouseX, mouseY, recruit);
        for (Slot slot : s.getMenu().slots)
            OpenField.field(g, x + slot.x - 1, y + slot.y - 1, 18, 18);

        if (group != null) { // the mod makes it a moment later, and forgets it when the window changes size
            group.setX(x + 89);
            group.setY(y + 76);
            group.setWidth(80);
            if (group.visible) g.renderOutline(x + 88, y + 75, 82, 14, RecruitsLook.EDGE);
        }

        int one = x + 8, two = x + 96;
        OpenField.meter(g, font, Items.REDSTONE, "Health", Mth.ceil(recruit.getHealth()) + "/" + Mth.ceil(recruit.getMaxHealth()),
                recruit.getHealth() / recruit.getMaxHealth(), 0xFFE0453A, one, y + 93, STAT);
        OpenField.meter(g, font, Items.BREAD, "Hunger", Mth.ceil(recruit.getHunger()) + "%", recruit.getHunger() / 100, 0xFF6DBB5A, one, y + 107, STAT);
        OpenField.meter(g, font, Items.GOLDEN_APPLE, "Morale", Mth.ceil(recruit.getMorale()) + "%", recruit.getMorale() / 100, 0xFFE8B649, one, y + 121, STAT);
        OpenField.stat(g, font, Items.EXPERIENCE_BOTTLE, "Level", recruit.getXpLevel() + "", two, y + 94, SHORT_STAT);
        OpenField.stat(g, font, Items.LAPIS_LAZULI, "XP", recruit.getXp() + "", two, y + 108, SHORT_STAT);
        OpenField.stat(g, font, Items.SKELETON_SKULL, "Kills", recruit.getKills() + "", two, y + 122, SHORT_STAT);
    }

    private static void pick(List<String> names, int state) {
        AbstractWidget w = state >= 0 && state < names.size() ? buttons.get(names.get(state)) : null;
        if (w != null) RecruitsLook.picked.add(w);
    }
}

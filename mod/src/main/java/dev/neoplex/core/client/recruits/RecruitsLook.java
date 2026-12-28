package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.ClientManager;
import dev.neoplex.core.NeoplexCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Draws Villager Recruits' screens in the style of the Neoplex menu. The panels are our own pictures in the
 * built-in pack resourcepacks/recruits_look (made by tools/recruits_textures.py; nothing of the mod's is copied).
 * Buttons, text and list colours are swapped while one of its screens is being drawn, so no other screen changes.
 */
public final class RecruitsLook {
    public static final int CORAL = 0xFFFF8559;

    /** True only while a Recruits screen is being drawn. */
    public static boolean on;
    /** True while a button that shows a choice (group, formation) draws itself: enabled means picked. */
    public static boolean choice;

    /** True while a recruit is drawn on a panel. */
    private static boolean portrait;

    /** Order buttons that show what the recruits are doing right now. Filled again for every frame. */
    public static final List<AbstractWidget> picked = new ArrayList<>();
    /** The button a screen is for, if it has one. Set again for every frame. */
    static AbstractWidget main;

    private RecruitsLook() {}

    /** The language key of a text, or its plain words if it has none. */
    static String key(Component text) {
        return text.getContents() instanceof TranslatableContents t ? t.getKey() : text.getString();
    }

    private static final Set<String> SMALL_WORDS = Set.of("a", "an", "and", "at", "for", "in", "of", "or", "the", "to", "with");

    /** The mod's own labels in title case. Names, numbers and anything else it didn't translate stay as they are. */
    public static Component titled(Component text) {
        return text.getContents() instanceof TranslatableContents ? label(text).copy().withStyle(text.getStyle()) : text;
    }

    /** "Hold my Position!" becomes "Hold My Position". Only English is recapitalised. */
    static Component label(Component text) {
        String s = text.getString().replaceFirst("!$", "");
        if (!Minecraft.getInstance().getLanguageManager().getSelected().startsWith("en_")) return Component.literal(s);
        String[] words = s.split(" ");
        for (int i = 0; i < words.length; i++)
            if (!words[i].isEmpty() && (i == 0 || !SMALL_WORDS.contains(words[i])))
                words[i] = Character.toUpperCase(words[i].charAt(0)) + words[i].substring(1);
        return Component.literal(String.join(" ", words));
    }

    /** The recruit, looking at the mouse, without its name tag, which would be cut off. */
    static void portrait(GuiGraphics g, int left, int top, int right, int bottom, int size, int mouseX, int mouseY, LivingEntity recruit) {
        portrait = true;
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, left, top, right, bottom, size, 0.0625F, mouseX, mouseY, recruit);
        portrait = false;
    }

    static boolean isRecruits(Screen s) {
        String n = s.getClass().getName();
        return n.startsWith("com.talhanation.recruits.client.gui.") && !n.contains(".worldmap.");
    }

    /** Buttons drawn in coral this frame, as x, y, right, bottom. Their text stays white. */
    private static final List<int[]> coral = new ArrayList<>();
    /** A coral area we drew ourselves (a sheet's header), so the mod's text on it stays white. */
    static void coralArea(int x0, int y0, int x1, int y1) { coral.add(new int[]{x0, y0, x1, y1}); }

    /** True while an item's count is drawn, which stays white too. */
    public static boolean count;
    /** True while a drop-down list draws itself. Its open part can hang over the edge of the panel. */
    public static boolean list;

    /** Whether text at x, y is on one of the mod's panels, and not in another mod's list beside it. */
    private static boolean ours(float x, float y) {
        if (list) return true;
        if (PanelStyle.on) return PanelStyle.inPanel(x, y);
        return !(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> s)
                || x >= s.getGuiLeft() && y >= s.getGuiTop() && x < s.getGuiLeft() + s.getXSize() && y < s.getGuiTop() + s.getYSize();
    }

    private static boolean onCoral(float x, float y) {
        if (list) return false;
        for (int[] b : coral) if (x >= b[0] && y >= b[1] && x < b[2] && y < b[3]) return true;
        return false;
    }

    /** The mod writes in white and greys meant for dark buttons and grey panels; on paper that becomes ink. */
    public static int text(GuiGraphics g, int color, float textX, float textY) {
        if (!on || count || color == PanelStyle.WHITE) return color;
        Matrix4f m = g.pose().last().pose();
        float x = m.m30() + textX * m.m00(), y = m.m31() + textY * m.m11();
        if (!ours(x, y)) return color;
        if (onCoral(x, y)) return PanelStyle.WHITE;
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
        if (red == green && green == blue) return red < 80 || red >= 200 ? PanelStyle.INK : red == 160 ? 0xFF8F877B : PanelStyle.MUTED;
        if (color == PanelStyle.HINT || (red * 3 + green * 6 + blue) / 10 < 150) return red > 200 ? PanelStyle.DARK : color;
        return PanelStyle.MUTED;
    }

    /** Dark text looks smudged with a shadow. */
    public static boolean shadow(GuiGraphics g, boolean shadow, float textX, float textY) {
        if (!on || count || !shadow) return shadow;
        Matrix4f m = g.pose().last().pose();
        float x = m.m30() + textX * m.m00(), y = m.m31() + textY * m.m11();
        return !ours(x, y) || onCoral(x, y);
    }

    /** The opaque greys of lists and drop-downs become paper, and the noble's bright green bar becomes coral. */
    public static int fill(int color) {
        if (on && color == 0x80000000) return 0; // behind a check box
        if (!on || (color >>> 24) != 0xFF) return color;
        if (color == 0xFF00FF00) return CORAL;
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        if (r != g || g != b) return color;
        if (r > 200) return PanelStyle.INK; // arrows and text cursors
        if (r < 30 || r == 160) return PanelStyle.PAPER; // 160 is the message box
        return r < 90 ? PanelStyle.WHITE : r < 120 ? 0xFFF4E3D8 : r < 145 ? PanelStyle.WHITE : 0xFFBDB6AA;
    }

    public static void tab(GuiGraphics g, Component name, int x, int y, int w, boolean open, boolean hovered) {
        PanelStyle.tab(g, Minecraft.getInstance().font, name, x, y, w, open, hovered);
    }

    /** Draws a button background or a scroll bar. Returns false if the sprite is neither. */
    public static boolean button(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        if (!sprite.getNamespace().equals("minecraft")) return false;
        boolean choice = RecruitsLook.choice, now = false;
        for (AbstractWidget p : picked) now |= p.getX() == x && p.getY() == y;
        boolean enabled, hovered;
        switch (sprite.getPath()) {
            case "widget/button" -> { enabled = true; hovered = false; }
            case "widget/button_highlighted" -> { enabled = true; hovered = true; }
            case "widget/button_disabled" -> { enabled = false; hovered = false; }
            case "widget/text_field", "widget/text_field_highlighted" -> {
                PanelStyle.field(g, x, y, w, h, sprite.getPath().endsWith("ed"));
                return true;
            }
            case "widget/checkbox", "widget/checkbox_highlighted", "widget/checkbox_selected", "widget/checkbox_selected_highlighted" -> {
                boolean ticked = sprite.getPath().contains("selected");
                PanelStyle.button(g, x, y, w, h, true, false, ticked);
                if (ticked) for (int i = 0; i < 9; i++) { // a tick
                    int up = i < 3 ? i : 6 - i, left = x + w / 2 - 4 + i, middle = y + h / 2 + up;
                    g.fill(left, middle - 1, left + 1, middle + 2, PanelStyle.WHITE);
                }
                return true;
            }
            case "widget/scroller" -> {
                g.fill(x + w - 3, y, x + w - 1, y + h, 0xFFBDB6AA);
                return true;
            }
            case "widget/scroller_background" -> { return true; }
            default -> { return false; }
        }
        if (PanelStyle.on && !PanelStyle.inPanel(x, y)) return false; // another mod's button, such as JEI's
        if (!PanelStyle.on) h--; // the mod stacks its buttons without a gap
        boolean isMain = main != null && main.getX() == x && main.getY() == y, on = now || choice && enabled;
        PanelStyle.button(g, x, y, w, h, enabled || choice, hovered, isMain || on);
        if (isMain && enabled || !isMain && on && h <= 30) coral.add(new int[]{x, y, x + w, y + h});
        return true;
    }

    @EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
    public static final class GameEvents {
        /** FTB Library puts its icons in the top left corner, which covers our panels on small windows. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void noSidebar(ScreenEvent.Init.Post e) {
            if (!isRecruits(e.getScreen())) return;
            for (GuiEventListener w : List.copyOf(e.getListenersList()))
                if (w.getClass().getName().startsWith("dev.ftb.mods.ftblibrary.sidebar.")) e.removeListener(w);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void titleCase(ScreenEvent.Init.Post e) {
            if (!isRecruits(e.getScreen())) return;
            boolean promote = e.getScreen().getClass().getSimpleName().contains("Promote"); // its one column of buttons has room to spare
            for (GuiEventListener w : e.getListenersList()) {
                if (!(w instanceof Button b)) continue;
                b.setMessage(titled(b.getMessage()));
                int missing = Minecraft.getInstance().font.width(b.getMessage()) + 8 - b.getWidth();
                if (!promote || missing <= 0) continue;
                b.setX(b.getX() - missing / 2);
                b.setWidth(b.getWidth() + missing);
            }
        }

        /** The mod's faction screen can leave the shared coin at a count of 0, which reads as no coin at all. */
        @SubscribeEvent
        public static void coin(ScreenEvent.Init.Pre e) {
            if (isRecruits(e.getScreen()) && ClientManager.currency != null && ClientManager.currency.getCount() == 0) ClientManager.currency.setCount(1);
        }

        @SubscribeEvent
        public static void noNameTag(RenderNameTagEvent e) {
            if (portrait) e.setCanRender(TriState.FALSE);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void before(ScreenEvent.Render.Pre e) {
            on = isRecruits(e.getScreen());
            PanelStyle.start(e.getScreen());
            picked.clear();
            main = null;
            coral.clear();
            count = list = false;
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void after(ScreenEvent.Render.Post e) { on = PanelStyle.on = false; }
    }

    @EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent
        public static void packs(AddPackFindersEvent e) {
            if (e.getPackType() != PackType.CLIENT_RESOURCES || !ModList.get().isLoaded("recruits")) return;
            e.addPackFinders(ResourceLocation.fromNamespaceAndPath(NeoplexCore.MOD_ID, "resourcepacks/recruits_look"),
                    PackType.CLIENT_RESOURCES, Component.literal("Neoplex Recruits Look"), PackSource.BUILT_IN, true, Pack.Position.TOP);
        }
    }
}

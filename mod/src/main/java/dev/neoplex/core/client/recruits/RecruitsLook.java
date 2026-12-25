package dev.neoplex.core.client.recruits;

import dev.neoplex.core.NeoplexCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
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

import java.util.ArrayList;
import java.util.List;

/**
 * Draws Villager Recruits' screens in the style of the Neoplex menu. The panels are our own pictures in the
 * built-in pack resourcepacks/recruits_look (made by tools/recruits_textures.py; nothing of the mod's is copied).
 * Buttons, text and list colours are swapped while one of its screens is being drawn, so no other screen changes.
 */
public final class RecruitsLook {
    public static final int CORAL = 0xFFFF8559, TEXT = 0xFFD8D8DC, DIM = 0xFFA0A0A6;
    private static final int LABEL_GREY = 0x404040; // the colour the mod writes its labels in, for light panels
    private static final int STATE_RED = 0xFFE0534A; // what a group is doing, in tiny letters under it

    /** True only while a Recruits screen is being drawn. */
    public static boolean on;
    /** True while a button that shows a choice (group, formation) draws itself: enabled means picked. */
    public static boolean choice;

    /** True while a recruit is drawn on a panel. */
    private static boolean portrait;

    /** Order buttons that show what the recruits are doing right now. Filled again for every frame. */
    public static final List<AbstractWidget> picked = new ArrayList<>();
    public static final int PANEL = 0xFF1A1B20, EDGE = 0xFF4A4C57, FIELD = 0xFF101115, FIELD_EDGE = 0xFF34363F;

    private RecruitsLook() {}

    /** The language key of a text, or its plain words if it has none. */
    static String key(Component text) {
        return text.getContents() instanceof TranslatableContents t ? t.getKey() : text.getString();
    }

    /** "Hold my Position!" becomes "Hold My Position". Only English is recapitalised. */
    static Component label(Component text) {
        String s = text.getString().replaceFirst("!$", "");
        if (!Minecraft.getInstance().getLanguageManager().getSelected().startsWith("en_")) return Component.literal(s);
        String[] words = s.split(" ");
        for (int i = 0; i < words.length; i++)
            if (!words[i].isEmpty() && (i == 0 || !words[i].equals("at") && !words[i].equals("to")))
                words[i] = Character.toUpperCase(words[i].charAt(0)) + words[i].substring(1);
        return Component.literal(String.join(" ", words));
    }

    static void box(GuiGraphics g, int x, int y, int w, int h, int fill, int edge) {
        g.fill(x, y, x + w, y + h, fill);
        g.renderOutline(x, y, w, h, edge);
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

    /** Dark label text and the tiny red notes become light; any other colour is kept. */
    public static int text(int color) {
        if (!on) return color;
        return (color & 0xFFFFFF) == LABEL_GREY ? TEXT : color == STATE_RED ? 0xFFFFA796 : color;
    }

    /** Opaque greys of lists and dropdowns become panel shades, and the noble's bright green bar becomes coral. */
    public static int fill(int color) {
        if (!on || (color >>> 24) != 0xFF) return color;
        if (color == 0xFF00FF00) return CORAL;
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        if (r != g || g != b) return color;
        if (OpenField.on) return OpenField.shade(r);
        int v = r < 30 ? 0x0F : r < 90 ? 0x22 : r < 120 ? 0x3A : r < 145 ? 0x2A : r == 160 ? 0x0F : 0x70; // 160 is the message box
        return 0xFF000000 | v << 16 | v + 1 << 8 | v + 6;
    }

    /** Draws a button background. Returns false if the sprite isn't one of the plain button sprites. */
    public static boolean button(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        if (!sprite.getNamespace().equals("minecraft")) return false;
        boolean choice = RecruitsLook.choice, now = false;
        for (AbstractWidget p : picked) now |= p.getX() == x && p.getY() == y;
        int fill, line;
        switch (sprite.getPath()) {
            case "widget/button" -> { fill = choice || now ? 0x40FF8559 : 0x66000000; line = choice || now ? CORAL : 0x66FFFFFF; }
            case "widget/button_highlighted" -> { fill = choice || now ? 0x60FF8559 : 0x2EFFFFFF; line = choice || now ? CORAL : 0xDDFFFFFF; }
            case "widget/button_disabled" -> { fill = choice ? 0x66000000 : 0x40000000; line = choice ? 0x44FFFFFF : 0x22FFFFFF; }
            default -> { return false; }
        }
        if (OpenField.on) {
            if (!OpenField.inPanel(x, y)) return false; // another mod's button, such as JEI's
            boolean enabled = !sprite.getPath().equals("widget/button_disabled"), hovered = sprite.getPath().equals("widget/button_highlighted");
            if (OpenField.orders) OpenField.order(g, x, y, w, h, enabled || choice, hovered, now || choice && enabled);
            else OpenField.button(g, x, y, w, h, enabled, hovered);
            return true;
        }
        g.fill(x, y, x + w, y + h, fill);
        g.renderOutline(x, y, w, h, line);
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

        @SubscribeEvent
        public static void noNameTag(RenderNameTagEvent e) {
            if (portrait) e.setCanRender(TriState.FALSE);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void before(ScreenEvent.Render.Pre e) {
            on = isRecruits(e.getScreen());
            OpenField.start(e.getScreen());
            picked.clear();
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void after(ScreenEvent.Render.Post e) { on = OpenField.on = false; }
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

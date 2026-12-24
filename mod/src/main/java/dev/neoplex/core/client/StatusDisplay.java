package dev.neoplex.core.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.StatusPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * The status display: where you are, your bank balance, and the season and time, in a corner of the
 * screen in Minecraft's own font. Season and time show in every world; the rest only on a server or
 * world where Neoplex rules are on.
 */
public final class StatusDisplay {
    static final int CORAL = 0xFFFF8559, RED = 0xFFFF6B5E, GREEN = 0xFF7ED69B, WHITE = 0xFFFFFFFF, GREY = 0xFFD0D0D0;
    static final KeyMapping CYCLE = new KeyMapping("Neoplex: status display (full, compact, hidden)",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "Neoplex");

    @EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent
        public static void layers(RegisterGuiLayersEvent e) {
            e.registerAbove(VanillaGuiLayers.SCOREBOARD_SIDEBAR, ResourceLocation.fromNamespaceAndPath(NeoplexCore.MOD_ID, "status"),
                    (g, delta) -> render(g));
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) { e.register(CYCLE); }
    }

    @EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            while (CYCLE.consumeClick()) {
                ClientConfig.Mode m = ClientConfig.MODE.get();
                ClientConfig.Mode next = ClientConfig.Mode.values()[(m.ordinal() + 1) % ClientConfig.Mode.values().length];
                ClientConfig.MODE.set(next);
                ClientConfig.SPEC.save();
                var mc = Minecraft.getInstance();
                if (mc.player != null) mc.player.displayClientMessage(Component.literal("Status display: " + next.name().toLowerCase(java.util.Locale.ROOT)), true);
            }
        }

        @SubscribeEvent
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut e) { ClientStatus.current = null; }
    }

    static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        ClientConfig.Mode mode = ClientConfig.MODE.get();
        if (mode == ClientConfig.Mode.HIDDEN) return;
        Font font = mc.font;
        StatusPayload s = ClientStatus.current;
        boolean overworld = mc.level.dimension() == Level.OVERWORLD; // seasons and the clock only mean something there
        String when = overworld ? season(mc.level) + time(mc.level) : "";

        List<Component> lines = new ArrayList<>();
        int bar = CORAL;
        if (mode == ClientConfig.Mode.COMPACT) {
            if (s != null) {
                lines.add(Component.literal(s.safe() ? "Safe" : "Rogue").withColor(s.safe() ? GREEN : RED)
                        .append(Component.literal("  " + s.bank() + (when.isEmpty() ? "" : "  ")).withColor(WHITE))
                        .append(Component.literal(when).withColor(GREY)));
            } else if (!when.isEmpty()) lines.add(Component.literal(when).withColor(GREY));
        } else {
            if (s != null) {
                String zone = s.safe() ? "Safe Zone" : "Rogue Lands";
                Component first = Component.literal(zone).withColor(s.safe() ? GREEN : RED);
                if (!s.place().equals(zone)) {
                    String place = s.place();
                    if (font.width(place) > 140) place = font.plainSubstrByWidth(place, 134) + "…";
                    first = first.copy().append(Component.literal(" · " + place).withColor(WHITE));
                }
                lines.add(first);
                lines.add(Component.literal(s.bank()).withColor(WHITE));
                if (!s.debt().isEmpty()) lines.add(Component.literal("Debt " + s.debt()).withColor(RED));
            }
            if (!when.isEmpty()) lines.add(Component.literal(when).withColor(GREY));
        }
        if (lines.isEmpty()) return;
        if (s != null && !s.safe()) bar = RED;

        int pad = 4, lh = font.lineHeight + 2;
        int w = 0;
        for (Component c : lines) w = Math.max(w, font.width(c));
        int boxW = w + pad * 2, boxH = lines.size() * lh + pad * 2 - 2 + 2;
        int sw = g.guiWidth(), sh = g.guiHeight();
        int ox = ClientConfig.OFFSET_X.get(), oy = ClientConfig.OFFSET_Y.get();
        ClientConfig.Corner c = ClientConfig.CORNER.get();
        int x = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.BOTTOM_LEFT) ? ox : sw - boxW - ox;
        int y = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.TOP_RIGHT) ? oy : sh - boxH - oy;
        if (c == ClientConfig.Corner.TOP_RIGHT) y += effectRows(mc); // stay below the potion effect icons
        g.fill(x, y, x + boxW, y + boxH, 0x80000000);
        g.fill(x, y, x + boxW, y + 1, bar);
        int ty = y + pad + 1;
        for (Component line : lines) {
            g.drawString(font, line, x + pad, ty, WHITE, true);
            ty += lh;
        }
    }

    /** Height the vanilla effect icons take in the top-right corner: beneficial row at the top, harmful row under it. */
    static int effectRows(Minecraft mc) {
        boolean good = false, bad = false;
        for (var e : mc.player.getActiveEffects()) {
            if (!e.showIcon()) continue;
            if (e.getEffect().value().isBeneficial()) good = true; else bad = true;
        }
        return bad ? 52 : good ? 26 : 0;
    }

    /** 0 ticks is 6:00 AM in Minecraft. */
    static String time(Level level) {
        long t = (level.getDayTime() + 6000) % 24000;
        int h = (int) (t / 1000), m = (int) ((t % 1000) * 60 / 1000);
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return String.format(java.util.Locale.ROOT, "%d:%02d %s", h12, m, h < 12 ? "AM" : "PM");
    }

    private static Method getState, getSubSeason;
    private static boolean seasonsLooked;

    /** "Early Summer · " from Serene Seasons, if it's installed; read by reflection so it isn't required. */
    private static String seasonCache = "";
    private static long seasonAt = Long.MIN_VALUE;

    static String season(ClientLevel level) {
        long now = level.getGameTime();
        if (Math.abs(now - seasonAt) < 20) return seasonCache; // once a second is plenty
        seasonAt = now;
        return seasonCache = readSeason(level);
    }

    private static String readSeason(ClientLevel level) {
        try {
            if (!seasonsLooked) {
                seasonsLooked = true;
                Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper");
                getState = helper.getMethod("getSeasonState", Level.class);
                getSubSeason = Class.forName("sereneseasons.api.season.ISeasonState").getMethod("getSubSeason");
            }
            if (getState == null) return "";
            Object sub = getSubSeason.invoke(getState.invoke(null, level));
            String[] parts = sub.toString().toLowerCase(java.util.Locale.ROOT).split("_");
            StringBuilder b = new StringBuilder();
            for (String p : parts) b.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
            return b.toString().trim() + " · ";
        } catch (Throwable t) {
            getState = null;
            return "";
        }
    }

    private StatusDisplay() {}
}

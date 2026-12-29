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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
    static final KeyMapping CYCLE = new KeyMapping("Neoplex corner display (full, compact, hidden)",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, "Neoplex");
    // J and . are free in the full pack (N is Simple Voice Chat's and the guns mod's)
    static final KeyMapping MENU = new KeyMapping("Neoplex menu",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "Neoplex");

    @EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent
        public static void layers(RegisterGuiLayersEvent e) {
            e.registerAbove(VanillaGuiLayers.SCOREBOARD_SIDEBAR, ResourceLocation.fromNamespaceAndPath(NeoplexCore.MOD_ID, "status"),
                    (g, delta) -> render(g));
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) { e.register(CYCLE); e.register(MENU); }
    }

    @EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            TerrainMap.tick();
            while (MENU.consumeClick()) {
                var mc = Minecraft.getInstance();
                if (mc.screen != null || mc.player == null) continue;
                if (ClientStatus.current == null)
                    mc.player.displayClientMessage(Component.literal("The Neoplex menu works where the Neoplex rules are on."), true);
                else NeoplexScreen.open();
            }
            while (CYCLE.consumeClick()) {
                ClientConfig.Mode m = ClientConfig.MODE.get();
                ClientConfig.Mode next = m == ClientConfig.Mode.COMPACT ? ClientConfig.Mode.FULL : m == ClientConfig.Mode.FULL ? ClientConfig.Mode.HIDDEN : ClientConfig.Mode.COMPACT;
                ClientConfig.MODE.set(next);
                ClientConfig.SPEC.save();
                var mc = Minecraft.getInstance();
                if (mc.player != null) mc.player.displayClientMessage(Component.literal("Status display: " + next.name().toLowerCase(java.util.Locale.ROOT)), true);
            }
        }

        @SubscribeEvent
        public static void chat(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System e) {
            if (!e.isOverlay() && Minecraft.getInstance().screen instanceof NeoplexScreen s) s.reply(e.getMessage());
        }

        @SubscribeEvent
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut e) { ClientStatus.current = null; }
    }

    /** One piece of a display row: an item icon, the zone shield, or text. */
    private record Seg(ItemStack item, int shield, Component text) {
        static Seg item(ItemStack i) { return new Seg(i, 0, null); }
        static Seg shield(boolean safe) { return new Seg(null, safe ? 1 : 2, null); }
        static Seg text(Component c) { return new Seg(null, 0, c); }
        int width(Font f) { return text != null ? f.width(text) : 16; }
    }

    // Bank animation: the shown number eases toward the real one, and the change shows beside it for a while.
    private static long bankTarget = Long.MIN_VALUE, bankShownFrom, bankDelta;
    private static long bankChangedAt;
    private static String bankSuffix = "";
    // Zone changes: the place row slides in and a note under it says what that means, then folds away.
    private static String lastPlace;
    private static Boolean lastSafe;
    private static long placeAt = 0, roguedAt = 0; // 0, not MIN_VALUE: now - MIN_VALUE overflows
    private static float safeMix = 1f; // 1 = green, 0 = red, eased between
    static final long NOTE_MS = 4000;

    private static final ItemStack CLOCK = new ItemStack(Items.CLOCK);
    private static ItemStack coin;

    static ItemStack coin() {
        if (coin == null) coin = new ItemStack(Items.GOLD_NUGGET); // Numismatics' coins look like grey gears at this size
        return coin;
    }

    static ItemStack seasonIcon(String season) {
        String l = season.toLowerCase(java.util.Locale.ROOT);
        if (l.contains("spring")) return new ItemStack(Items.OAK_SAPLING);
        if (l.contains("summer")) return new ItemStack(Items.SUNFLOWER);
        if (l.contains("autumn") || l.contains("fall")) return new ItemStack(Items.PUMPKIN);
        if (l.contains("winter")) return new ItemStack(Items.SNOWBALL);
        return ItemStack.EMPTY;
    }

    /** The bank text as it should look right now, counting toward the latest balance. */
    static String bankText(String bank, long now) {
        int i = 0;
        StringBuilder digits = new StringBuilder();
        while (i < bank.length() && (Character.isDigit(bank.charAt(i)) || bank.charAt(i) == ',')) {
            if (bank.charAt(i) != ',') digits.append(bank.charAt(i));
            i++;
        }
        if (digits.isEmpty() || digits.length() > 15) return bank;
        long value = Long.parseLong(digits.toString());
        bankSuffix = bank.substring(i);
        if (bankTarget == Long.MIN_VALUE) { bankTarget = value; bankShownFrom = value; }
        else if (value != bankTarget) {
            bankShownFrom = shownBank(now);
            bankDelta = value - bankTarget + (now - bankChangedAt < 3000 ? bankDelta : 0);
            bankTarget = value;
            bankChangedAt = now;
        }
        return String.format(java.util.Locale.ROOT, "%,d", shownBank(now)) + bankSuffix;
    }

    static long shownBank(long now) {
        double t = Math.min(1.0, (now - bankChangedAt) / 600.0);
        t = 1 - (1 - t) * (1 - t); // ease out
        return Math.round(bankShownFrom + (bankTarget - bankShownFrom) * t);
    }

    // Paper and ink, like the quest book and the Neoplex menu
    static final int CREAM = 0xFFFCF8F1, CREAM_LOW = 0xFFF4ECDF, BEHIND = 0xFFE8DCCB, EDGE = 0xFF5B4632, INK = 0xFF3A2E25,
            SOFT_INK = 0xFF8A7B6A, SAFE_INK = 0xFF2E7D46, ROGUE_INK = 0xFFB8322A, SLOT = 0xFFB49A7A;

    /** Season colours: main, dark, light. The frame, ribbon and rosette all take them, so the season reads at a glance. */
    static int[] seasonColors(String key) {
        return switch (key) {
            case "spring" -> new int[]{0xFF7BB662, 0xFF4F8A3C, 0xFFA6D68C};
            case "summer" -> new int[]{0xFFE9B53B, 0xFFB9831C, 0xFFF6D77C};
            case "autumn" -> new int[]{0xFFE0763F, 0xFFA84A22, 0xFFF2A374};
            case "winter" -> new int[]{0xFF5B9BD5, 0xFF3A6FA6, 0xFF9CC6EE};
            default -> new int[]{0xFFB49A7A, 0xFF7F6850, 0xFFD6C3A8};
        };
    }

    static String seasonKey(String season) {
        String l = season.toLowerCase(java.util.Locale.ROOT);
        if (l.contains("spring")) return "spring";
        if (l.contains("summer")) return "summer";
        if (l.contains("autumn") || l.contains("fall")) return "autumn";
        if (l.contains("winter")) return "winter";
        return "none";
    }

    static ResourceLocation hud(String name) { return ResourceLocation.fromNamespaceAndPath(NeoplexCore.MOD_ID, "textures/gui/hud/" + name + ".png"); }

    static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        ClientConfig.Mode mode = ClientConfig.MODE.get();
        if (mode == ClientConfig.Mode.HIDDEN) return;
        Font font = mc.font;
        long now = net.minecraft.Util.getMillis();
        StatusPayload s = ClientStatus.current;
        boolean overworld = mc.level.dimension() == Level.OVERWORLD; // seasons and the clock only mean something there
        String season = overworld ? season(mc.level) : "";
        if (season.endsWith(" · ")) season = season.substring(0, season.length() - 3);
        String clock = overworld ? time(mc.level) : "";

        if (s == null) { lastSafe = null; lastPlace = null; bankTarget = Long.MIN_VALUE; }
        else {
            if (lastPlace != null && !s.place().equals(lastPlace)) placeAt = now;
            if (Boolean.TRUE.equals(lastSafe) && !s.safe()) roguedAt = now;
            lastPlace = s.place();
            lastSafe = s.safe();
            float goal = s.safe() ? 1f : 0f;
            safeMix += (goal - safeMix) * 0.12f;
            if (Math.abs(goal - safeMix) < 0.01f) safeMix = goal;
        }
        boolean compact = mode == ClientConfig.Mode.COMPACT;
        long sincePlace = now - placeAt;
        float note = s == null || compact ? 0f : sincePlace < 250 ? sincePlace / 250f : sincePlace < NOTE_MS - 400 ? 1f : sincePlace < NOTE_MS ? (NOTE_MS - sincePlace) / 400f : 0f;
        int graceLeft = s == null || s.safe() ? 0 : (int) Math.ceil((roguedAt + s.grace() * 1000L - now) / 1000.0);
        String noteText = s == null ? "" : s.safe()
                ? "Safe Zone" + (s.owner().isEmpty() ? "" : " · " + s.owner())
                : graceLeft > 0 ? "Grace " + graceLeft + "s" : "Anything goes";
        String key = overworld ? seasonKey(season) : "none";
        int[] sc = seasonColors(key);
        String bank = s == null ? "" : bankText(s.bank(), now);

        if (compact) { renderCompact(g, mc, font, s, bank, clock, overworld, sc, key); return; }

        String title = overworld ? (season.isEmpty() ? "Overworld" : season) : dimensionName(mc.level);
        Component titleC = Component.literal(title.toUpperCase(java.util.Locale.ROOT)).withStyle(st -> st.withFont(NeoplexScreen.BUNGEE));
        String day = overworld ? "Day " + (mc.level.getDayTime() / 24000L + 1) : "";
        int dayW = Math.round(font.width(day) * 0.75f);

        int w = 120;
        w = Math.max(w, 30 + font.width(titleC) + (day.isEmpty() ? 0 : dayW + 8) + 8);
        if (overworld) w = Math.max(w, 10 + Math.round(font.width(clock) * 1.5f) + 10);
        if (s != null) {
            w = Math.max(w, 22 + font.width(s.place()) + 8);
            w = Math.max(w, 22 + font.width(bank) + (s.debt().isEmpty() ? 0 : 6 + font.width("owes " + s.debt())) + 8);
            if (note > 0) w = Math.max(w, 22 + Math.round(font.width(noteText) * 0.75f) + 8);
        }
        int noteH = Math.round(note * 9);
        int h = 24;                                   // season line
        if (overworld) h += 26;                       // the time and the sky
        if (s != null) h += 6 + 14 + noteH + 14;      // a little space, place, note, bank
        h += 6;

        int sw = g.guiWidth(), shh = g.guiHeight();
        int ox = ClientConfig.OFFSET_X.get(), oy = ClientConfig.OFFSET_Y.get();
        ClientConfig.Corner c = ClientConfig.CORNER.get();
        boolean left = c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.BOTTOM_LEFT;
        int x = left ? ox : sw - w - ox;
        int y = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.TOP_RIGHT) ? oy : shh - h - oy;
        if (c == ClientConfig.Corner.TOP_RIGHT) y += effectRows(mc); // stay below the potion effect icons

        card(g, x, y, w, h, sc);

        // Season: a small rosette and the name in the season's own colour; the day as a quiet extra
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(hud("rosette_" + key), x + 4, y + 3, 18, 18, 0, 0, 64, 64, 64, 64);
        g.drawString(font, titleC, x + 25, y + 8, 0xFF000000 | (sc[1] & 0xFFFFFF), false);
        if (!day.isEmpty()) small(g, font, day, x + w - 7 - dayW, y + 9, SOFT_INK);

        int ty = y + 24;
        if (overworld) {
            g.pose().pushPose();
            g.pose().translate(x + 8, ty, 0);
            g.pose().scale(1.5f, 1.5f, 1f);
            g.drawString(font, clock, 0, 0, INK, false);
            g.pose().popPose();
            drawSky(g, x + 8, ty + 17, w - 16, mc.level.getDayTime() % 24000L);
            ty += 26;
        }
        if (s != null) {
            ty += 6;
            float slide = sincePlace < 300 ? 1f - ease(sincePlace / 300f) : 0f;
            g.pose().pushPose();
            if (slide > 0) g.pose().translate(slide * 24, 0, 0);
            dot(g, x + 10, ty + 2, s.safe(), pulse(now - placeAt));
            g.drawString(font, s.place(), x + 22, ty, alpha(s.safe() ? SAFE_INK : ROGUE_INK, 1f - slide), false);
            g.pose().popPose();
            ty += 14;
            if (noteH > 0) {
                g.enableScissor(x, ty - 4, x + w, ty - 2 + noteH);
                small(g, font, noteText, x + 22, ty - 4 + (noteH - 8), alpha(graceLeft > 0 ? ROGUE_INK : SOFT_INK, note));
                g.disableScissor();
                ty += noteH;
            }
            coinMark(g, x + 10, ty + 1);
            g.drawString(font, bank, x + 22, ty, INK, false);
            if (!s.debt().isEmpty()) g.drawString(font, "owes " + s.debt(), x + 28 + font.width(bank), ty, ROGUE_INK, false);
            if (bankDelta != 0 && now - bankChangedAt < 2500) {
                float t = (now - bankChangedAt) / 2500f;
                String d = (bankDelta > 0 ? "+" : "−") + String.format(java.util.Locale.ROOT, "%,d", Math.abs(bankDelta));
                g.drawString(font, d, x + w - 8 - font.width(d), ty - Math.round(t * 6), alpha(bankDelta > 0 ? SAFE_INK : ROGUE_INK, 1f - t * t), false);
            }
            if (graceLeft > 0) { // a thin red line that drains while you can't be hurt yet
                float leftT = Math.max(0f, (roguedAt + s.grace() * 1000L - now) / (s.grace() * 1000f));
                g.fill(x + 3, y + h - 3, x + 3 + Math.round((w - 6) * leftT), y + h - 2, ROGUE_INK);
            }
        }
    }

    /** One quiet strip: season, time, then a zone dot and the bank. */
    static void renderCompact(GuiGraphics g, Minecraft mc, Font font, StatusPayload s, String bank, String clock, boolean overworld, int[] sc, String key) {
        int w = 6;
        if (overworld) w += 18 + font.width(clock) + 6;
        if (s != null) w += (overworld ? 9 : 0) + 12 + font.width(bank) + 6;
        if (w <= 6) return;
        int h = 20;
        int sw = g.guiWidth(), shh = g.guiHeight();
        int ox = ClientConfig.OFFSET_X.get(), oy = ClientConfig.OFFSET_Y.get();
        ClientConfig.Corner c = ClientConfig.CORNER.get();
        int x = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.BOTTOM_LEFT) ? ox : sw - w - ox;
        int y = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.TOP_RIGHT) ? oy : shh - h - oy;
        if (c == ClientConfig.Corner.TOP_RIGHT) y += effectRows(mc);
        card(g, x, y, w, h, sc);
        int tx = x + 4;
        if (overworld) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blit(hud("rosette_" + key), tx, y + 2, 16, 16, 0, 0, 64, 64, 64, 64);
            g.drawString(font, clock, tx + 18, y + 6, INK, false);
            tx += 18 + font.width(clock) + 6;
        }
        if (s != null) {
            if (overworld) { g.fill(tx, y + 5, tx + 1, y + h - 5, 0xFFE2D6C4); tx += 7; }
            dot(g, tx + 2, y + 8, s.safe(), 0f);
            g.drawString(font, bank, tx + 10, y + 6, INK, false);
        }
    }

    /** The card: cream paper with a thin edge in the season's colour and a soft shadow. */
    static void card(GuiGraphics g, int x, int y, int w, int h, int[] sc) {
        for (int k = 1; k <= 3; k++) g.fill(x + 1 + k, y + 1 + k, x + w - 1 + k, y + h - 1 + k, (0x12 - k * 4) << 24);
        int edge = 0xFF000000 | (sc[0] & 0xFFFFFF);
        g.fill(x + 1, y, x + w - 1, y + h, edge);
        g.fill(x, y + 1, x + w, y + h - 1, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, CREAM);
    }

    /** A small round dot: green in a Safe Zone, red in the Rogue Lands. */
    static void dot(GuiGraphics g, int x, int y, boolean safe, float pulse) {
        int main = safe ? 0xFF3FAE62 : 0xFFD9453D;
        g.fill(x + 1, y, x + 4, y + 5, main);
        g.fill(x, y + 1, x + 5, y + 4, main);
        g.fill(x + 1, y + 1, x + 2, y + 2, 0x80FFFFFF);
    }

    /** A small gold coin mark beside the bank. */
    static void coinMark(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 4, y + 5, 0xFFD9A21C);
        g.fill(x, y + 1, x + 5, y + 4, 0xFFD9A21C);
        g.fill(x + 1, y + 1, x + 4, y + 4, 0xFFF3C94B);
        g.fill(x + 1, y + 1, x + 2, y + 2, 0xFFFFF0A6);
    }

    static void small(GuiGraphics g, Font font, String text, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    static String dimensionName(ClientLevel level) {
        String p = level.dimension().location().getPath().replace('_', ' ');
        StringBuilder b = new StringBuilder();
        for (String part : p.split(" ")) if (!part.isEmpty()) b.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
        return b.toString().trim();
    }

    /** The day as a small painted sky in a framed slot, with the sun or moon riding along it. */
    static void drawSky(GuiGraphics g, int x, int y, int bw, long ticks) {
        float dayPos = ((ticks + 6000) % 24000) / 24000f; // 0 ticks = 6 AM; the sky runs midnight to midnight
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(hud("sky"), x, y, bw, 5, 0, 0, 256, 16, 256, 16);
        int mx = x + Math.round(dayPos * (bw - 1));
        boolean sun = dayPos > 0.25f && dayPos < 0.77f;
        g.blit(hud(sun ? "sun" : "moon"), mx - 4, y - 2, 8, 8, 0, 0, 16, 16, 16, 16);
    }

    /** Sky colour across a day, midnight to midnight. */
    static int sky(float t) {
        int night = 0x1B2340, dawn = 0xFF8559, day = 0x7EC8F2;
        if (t < 0.20f) return night;
        if (t < 0.27f) return lerp(night, dawn, (t - 0.20f) / 0.07f);
        if (t < 0.33f) return lerp(dawn, day, (t - 0.27f) / 0.06f);
        if (t < 0.71f) return day;
        if (t < 0.76f) return lerp(day, dawn, (t - 0.71f) / 0.05f);
        if (t < 0.82f) return lerp(dawn, night, (t - 0.76f) / 0.06f);
        return night;
    }

    static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gg = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bb = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (gg << 8) | bb;
    }

    static int alpha(int rgb, float a) {
        int al = Math.max(8, Math.min(255, Math.round(a * 255)));
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    static float ease(float t) { t = Math.max(0f, Math.min(1f, t)); return 1 - (1 - t) * (1 - t) * (1 - t); }

    /** A single soft beat of the shield when you walk into a new land. */
    static float pulse(long since) {
        if (since < 0 || since > 600) return 0f;
        return (float) Math.sin(Math.PI * since / 600.0);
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

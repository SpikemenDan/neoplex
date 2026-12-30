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
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut e) { ClientStatus.current = null; ClientStatus.outskirts = null; }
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
    static final int CREAM = 0xFFFCF8F1, CREAM_LOW = 0xFFF4ECDF, BEHIND = 0xFFE8DCCB, EDGE = 0xFF5B4632, INK = 0xFFFFFFFF,
            SOFT_INK = 0xFFD0D0D0, SAFE_INK = 0xFF7ED69B, ROGUE_INK = 0xFFFF6B5E, OUTSKIRTS_INK = 0xFFFFE27A, SLOT = 0xFFB49A7A;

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
        vignette(g, ClientStatus.current, net.minecraft.Util.getMillis());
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
        float note = s == null || compact || (!s.safe() && graceLeft(s, now) > 0) ? 0f : sincePlace < 250 ? sincePlace / 250f : sincePlace < NOTE_MS - 400 ? 1f : sincePlace < NOTE_MS ? (NOTE_MS - sincePlace) / 400f : 0f;
        int graceLeft = s == null || s.safe() ? 0 : (int) Math.ceil((roguedAt + s.grace() * 1000L - now) / 1000.0);
        String noteText = s == null ? "" : s.safe()
                ? "Safe Zone" + (s.owner().isEmpty() ? "" : " · " + s.owner())
                : graceLeft > 0 ? "" : outskirts(s) ? "PvP on · only " + s.owner() + " can build" : "Anything goes";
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
            w = Math.max(w, 22 + font.width(s.place() + " (00)") + 8);
            w = Math.max(w, 22 + font.width(bank) + (s.debt().isEmpty() ? 0 : 6 + font.width("owes " + s.debt())) + 8);
            if (note > 0) w = Math.max(w, 22 + Math.round(font.width(noteText) * 0.75f) + 8);
        }
        int noteH = Math.round(note * 9);
        int h = 24;                                   // season line
        if (overworld) h += 18;                       // the time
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
        g.drawString(font, titleC, x + 25, y + 8, 0xFF000000 | (sc[2] & 0xFFFFFF), true);
        if (!day.isEmpty()) small(g, font, day, x + w - 7 - dayW, y + 9, SOFT_INK);

        int ty = y + 24;
        if (overworld) {
            g.pose().pushPose();
            g.pose().translate(x + 8, ty, 0);
            g.pose().scale(1.5f, 1.5f, 1f);
            g.drawString(font, clock, 0, 0, INK, true);
            g.pose().popPose();
            ty += 18;
        }
        if (s != null) {
            ty += 6;
            float slide = sincePlace < 300 ? 1f - ease(sincePlace / 300f) : 0f;
            g.pose().pushPose();
            if (slide > 0) g.pose().translate(slide * 24, 0, 0);
            dot(g, x + 10, ty + 2, s, pulse(now - placeAt));
            g.drawString(font, s.place() + (graceLeft > 0 ? " (" + graceLeft + ")" : ""), x + 22, ty, alpha(ink(s), 1f - slide), true);
            g.pose().popPose();
            ty += 14;
            if (noteH > 0) {
                g.enableScissor(x, ty - 4, x + w, ty - 2 + noteH);
                small(g, font, noteText, x + 22, ty - 4 + (noteH - 8), alpha(graceLeft > 0 ? ROGUE_INK : SOFT_INK, note));
                g.disableScissor();
                ty += noteH;
            }
            coinMark(g, x + 10, ty + 1);
            g.drawString(font, bank, x + 22, ty, INK, true);
            if (!s.debt().isEmpty()) g.drawString(font, "owes " + s.debt(), x + 28 + font.width(bank), ty, ROGUE_INK, true);
            if (bankDelta != 0 && now - bankChangedAt < 2500) {
                float t = (now - bankChangedAt) / 2500f;
                String d = (bankDelta > 0 ? "+" : "−") + String.format(java.util.Locale.ROOT, "%,d", Math.abs(bankDelta));
                g.drawString(font, d, x + w - 8 - font.width(d), ty - Math.round(t * 6), alpha(bankDelta > 0 ? SAFE_INK : ROGUE_INK, 1f - t * t), true);
            }
        }
    }

    /** Three quiet rows, right-aligned: season and day with the time, a zone dot with the zone, then the bank. */
    static void renderCompact(GuiGraphics g, Minecraft mc, Font font, StatusPayload s, String bank, String clock, boolean overworld, int[] sc, String key) {
        String line1 = overworld ? seasonDay(mc.level) : dimensionName(mc.level);
        int gl = s == null ? 0 : graceLeft(s, net.minecraft.Util.getMillis());
        String zone = s == null ? "" : (s.safe() ? "Safe Zone" : outskirts(s) ? "Outskirts" : "Rogue Lands") + (gl > 0 ? " (" + gl + ")" : "");
        int w1 = (overworld ? 14 : 0) + font.width(line1) + (clock.isEmpty() ? 0 : 6 + font.width(clock));
        int w2 = s == null ? 0 : 9 + font.width(zone);
        String money = s == null ? "" : bank + (s.debt().isEmpty() ? "" : "  owes " + s.debt());
        int w3 = s == null ? 0 : 9 + font.width(money);
        int w = Math.max(w1, Math.max(w2, w3));
        if (w <= 0) return;
        int rows = s == null ? 1 : 3, h = rows * 11;
        int sw = g.guiWidth(), shh = g.guiHeight();
        int ox = ClientConfig.OFFSET_X.get(), oy = ClientConfig.OFFSET_Y.get();
        ClientConfig.Corner c = ClientConfig.CORNER.get();
        boolean left = c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.BOTTOM_LEFT;
        int y = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.TOP_RIGHT) ? oy : shh - h - oy;
        if (c == ClientConfig.Corner.TOP_RIGHT) y += effectRows(mc);
        // each row lines up with the screen edge on its side
        int x = left ? ox : sw - ox - w1;
        // time first, then the season's icon and "Summer, Day 9"
        if (!clock.isEmpty()) { g.drawString(font, clock, x, y + 1, INK, true); x += font.width(clock) + 6; }
        if (overworld) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blit(hud("rosette_" + key), x, y - 1, 11, 11, 0, 0, 64, 64, 64, 64);
            x += 14;
        }
        g.drawString(font, line1, x, y + 1, 0xFF000000 | (sc[2] & 0xFFFFFF), true);
        if (s == null) return;
        x = left ? ox : sw - ox - w2;
        dot(g, x + 1, y + 13, s, 0f);
        g.drawString(font, zone, x + 9, y + 12, ink(s), true);
        x = left ? ox : sw - ox - w3;
        coinMark(g, x + 1, y + 24);
        g.drawString(font, bank, x + 9, y + 23, INK, true);
        if (!s.debt().isEmpty()) g.drawString(font, "owes " + s.debt(), x + 9 + font.width(bank + "  "), y + 23, ROGUE_INK, true);
    }

    /** "Spring, Day 6": the season and the day within it, from Serene Seasons if it's there. */
    static String seasonDay(ClientLevel level) {
        String sub = season(level);
        if (sub.endsWith(" · ")) sub = sub.substring(0, sub.length() - 3);
        if (sub.isEmpty()) return "Day " + (level.getDayTime() / 24000L + 1);
        String name = sub.contains(" ") ? sub.substring(sub.lastIndexOf(' ') + 1) : sub;
        int day = seasonDayNumber(level);
        return day > 0 ? name + ", Day " + day : name;
    }

    private static Method cycleTicks, seasonDuration, dayDuration;

    static int seasonDayNumber(ClientLevel level) {
        try {
            if (getState == null) return 0;
            Object st = getState.invoke(null, level);
            if (cycleTicks == null) {
                Class<?> i = Class.forName("sereneseasons.api.season.ISeasonState");
                cycleTicks = i.getMethod("getSeasonCycleTicks"); seasonDuration = i.getMethod("getSeasonDuration"); dayDuration = i.getMethod("getDayDuration");
            }
            long t = ((Number) cycleTicks.invoke(st)).longValue(), sd = ((Number) seasonDuration.invoke(st)).longValue(), dd = ((Number) dayDuration.invoke(st)).longValue();
            return sd <= 0 || dd <= 0 ? 0 : (int) ((t % sd) / dd) + 1;
        } catch (Throwable t) {
            return 0;
        }
    }

        static void card(GuiGraphics g, int x, int y, int w, int h, int[] sc) {} // no box: text straight on the screen, like Sunlit Valley

    /** The server names open land near someone's Safe Zone "Outskirts": PvP is on, but strangers can't build there. */
    static boolean outskirts(StatusPayload s) { return !s.safe() && "Outskirts".equals(s.place()); }

    static int ink(StatusPayload s) { return s.safe() ? SAFE_INK : outskirts(s) ? OUTSKIRTS_INK : ROGUE_INK; }

    /** A small round dot: green in a Safe Zone, yellow in the Outskirts, red in the Rogue Lands. */
    static void dot(GuiGraphics g, int x, int y, StatusPayload s, float pulse) {
        int main = s.safe() ? 0xFF3FAE62 : outskirts(s) ? 0xFFE0C020 : 0xFFD9453D;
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
        g.drawString(font, text, 0, 0, color, true);
        g.pose().popPose();
    }

    private static Boolean vSafe = null;
    private static boolean vGrace = false;
    private static long vAt = -100_000L;
    private static boolean vGreen = true;

    /** A very light flash around the screen edge: green on walking into a Safe Zone, red when the grace period runs out. */
    static void vignette(GuiGraphics g, StatusPayload s, long now) {
        if (s == null) { vSafe = null; vGrace = false; return; }
        boolean inGrace = !s.safe() && Boolean.FALSE.equals(vSafe) && graceLeft(s, now) > 0;
        if (Boolean.FALSE.equals(vSafe) && s.safe()) { vAt = now; vGreen = true; }
        if (vGrace && !inGrace && !s.safe()) { vAt = now; vGreen = false; }
        vSafe = s.safe();
        vGrace = inGrace;
        long t = now - vAt;
        if (t < 0 || t > 1400) return;
        float a = t < 200 ? t / 200f : 1f - (t - 200) / 1200f;
        int peak = Math.round(a * 0x38);
        int rgb = vGreen ? 0x3FAE62 : 0xD9453D;
        int on = (peak << 24) | rgb, off = rgb;
        int w = g.guiWidth(), h = g.guiHeight(), d = Math.max(24, Math.min(w, h) / 6);
        g.fillGradient(0, 0, w, d, on, off);
        g.fillGradient(0, h - d, w, h, off, on);
        for (int i = 0; i < d; i++) { // sides: a column at a time, fading inward
            int c = (Math.round(peak * (1f - i / (float) d)) << 24) | rgb;
            g.fill(i, d, i + 1, h - d, c);
            g.fill(w - 1 - i, d, w - i, h - d, c);
        }
    }

    static int graceLeft(StatusPayload s, long now) { return s.safe() ? 0 : (int) Math.ceil((roguedAt + s.grace() * 1000L - now) / 1000.0); }

    static String dimensionName(ClientLevel level) {
        String p = level.dimension().location().getPath().replace('_', ' ');
        StringBuilder b = new StringBuilder();
        for (String part : p.split(" ")) if (!part.isEmpty()) b.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
        return b.toString().trim();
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

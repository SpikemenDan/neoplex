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
                ClientConfig.Mode next = ClientConfig.Mode.values()[(m.ordinal() + 1) % ClientConfig.Mode.values().length];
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
        int zoneColor = s == null ? CORAL : lerp(RED, GREEN, safeMix);

        int pad = 6, lh = 18, gap = 4;
        boolean compact = mode == ClientConfig.Mode.COMPACT;
        // The note under the place name: what this land is, for a few seconds after walking in
        long sincePlace = now - placeAt;
        float note = s == null || compact ? 0f : sincePlace < 250 ? sincePlace / 250f : sincePlace < NOTE_MS - 400 ? 1f : sincePlace < NOTE_MS ? (NOTE_MS - sincePlace) / 400f : 0f;
        int graceLeft = s == null || s.safe() ? 0 : (int) Math.ceil((roguedAt + s.grace() * 1000L - now) / 1000.0);
        Component noteText = s == null ? Component.empty() : s.safe()
                ? Component.literal("Safe Zone").withColor(GREEN).append(Component.literal(s.owner().isEmpty() ? "" : " · " + s.owner()).withColor(GREY))
                : Component.literal(graceLeft > 0 ? "Grace " + graceLeft + "s" : "Anything goes").withColor(graceLeft > 0 ? CORAL : GREY);

        // Rows: place, bank, then season and time
        List<List<Seg>> rows = new ArrayList<>();
        List<Seg> bankRow = new ArrayList<>();
        if (s != null) {
            bankRow.add(Seg.item(coin()));
            bankRow.add(Seg.text(Component.literal(bankText(s.bank(), now)).withColor(WHITE)));
            if (!s.debt().isEmpty()) bankRow.add(Seg.text(Component.literal("owes " + s.debt()).withColor(RED)));
        }
        List<Seg> whenRow = new ArrayList<>();
        if (overworld) {
            ItemStack icon = seasonIcon(season);
            if (!icon.isEmpty()) whenRow.add(Seg.item(icon));
            String day = "Day " + (mc.level.getDayTime() / 24000L + 1);
            whenRow.add(Seg.text(Component.literal(compact ? clock : (season.isEmpty() ? day : season)).withColor(GREY)));
            if (!compact) {
                whenRow.add(Seg.text(Component.literal("   "))); // breathing room before the time
                whenRow.add(Seg.text(Component.literal(clock).withColor(WHITE))); // right-aligned below
            }
        }
        if (compact) {
            List<Seg> row = new ArrayList<>();
            if (s != null) { row.add(Seg.shield(s.safe())); row.addAll(bankRow); }
            if (overworld) { row.add(Seg.item(CLOCK)); row.add(Seg.text(Component.literal(clock).withColor(GREY))); }
            if (!row.isEmpty()) rows.add(row);
        } else {
            if (s != null) {
                rows.add(List.of(Seg.shield(s.safe()), Seg.text(Component.literal(s.place()).withColor(s.safe() ? WHITE : RED))));
                rows.add(bankRow);
            }
            if (!whenRow.isEmpty()) rows.add(whenRow);
        }
        if (rows.isEmpty()) return;

        int w = 0;
        for (List<Seg> r : rows) {
            int rw = 0;
            for (Seg seg : r) rw += seg.width(font) + gap;
            w = Math.max(w, rw - gap);
        }
        if (note > 0) w = Math.max(w, 20 + font.width(noteText));
        if (!compact && overworld) w = Math.max(w, 104);
        boolean dayBar = !compact && overworld;
        int noteH = Math.round(note * 11);
        int boxW = w + pad * 2, boxH = rows.size() * lh + pad * 2 - 2 + noteH + (dayBar ? 2 : 0);
        int sw = g.guiWidth(), sh = g.guiHeight();
        int ox = ClientConfig.OFFSET_X.get(), oy = ClientConfig.OFFSET_Y.get();
        ClientConfig.Corner c = ClientConfig.CORNER.get();
        int x = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.BOTTOM_LEFT) ? ox : sw - boxW - ox;
        int y = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.TOP_RIGHT) ? oy : sh - boxH - oy;
        if (c == ClientConfig.Corner.TOP_RIGHT) y += effectRows(mc); // stay below the potion effect icons

        // Panel: dark glass with clipped corners and a zone-coloured top edge
        g.fill(x + 1, y, x + boxW - 1, y + boxH, 0x80101418);
        g.fill(x, y + 1, x + 1, y + boxH - 1, 0x80101418);
        g.fill(x + boxW - 1, y + 1, x + boxW, y + boxH - 1, 0x80101418);
        g.fill(x + 1, y, x + boxW - 1, y + 1, 0xFF000000 | zoneColor);
        // A soft glow of the zone colour that fades in when you cross into a new land
        float glow = s == null ? 0f : Math.max(0f, 1f - sincePlace / 1200f);
        if (glow > 0) g.fillGradient(x + 1, y + 1, x + boxW - 1, y + 14, ((int) (glow * 0x60) << 24) | (zoneColor & 0xFFFFFF), 0x00000000);

        int ty = y + pad;
        for (int ri = 0; ri < rows.size(); ri++) {
            List<Seg> r = rows.get(ri);
            boolean placeRow = !compact && s != null && ri == 0;
            int tx = x + pad;
            // The place name slides in from the right when it changes
            float slide = placeRow && sincePlace < 300 ? 1f - ease(sincePlace / 300f) : 0f;
            g.pose().pushPose();
            if (slide > 0) g.pose().translate(slide * 24, 0, 0);
            boolean whenRowFull = dayBar && ri == rows.size() - 1;
            for (int si = 0; si < r.size(); si++) {
                Seg seg = r.get(si);
                if (whenRowFull && si == r.size() - 1) tx = x + boxW - pad - seg.width(font); // the time sits at the right edge
                if (seg.item() != null) g.renderItem(seg.item(), tx, ty);
                else if (seg.shield() != 0) drawShield(g, tx, ty, seg.shield() == 1, placeRow ? pulse(now - placeAt) : 0f);
                else g.drawString(font, seg.text(), tx, ty + 4, alpha(WHITE, 1f - slide), true);
                tx += seg.width(font) + gap;
            }
            g.pose().popPose();
            // The bank change floats up and fades beside the balance
            if (!compact && s != null && ri == 1 && bankDelta != 0 && now - bankChangedAt < 2500) {
                float t = (now - bankChangedAt) / 2500f;
                String d = (bankDelta > 0 ? "+" : "−") + String.format(java.util.Locale.ROOT, "%,d", Math.abs(bankDelta));
                int col = bankDelta > 0 ? GREEN : RED;
                g.drawString(font, d, x + boxW - pad - font.width(d), ty + 4 - Math.round(t * 6), alpha(col, 1f - t * t), true);
            }
            ty += lh;
            if (placeRow && noteH > 0) {
                g.enableScissor(x, ty - 4, x + boxW, ty - 4 + noteH);
                g.drawString(font, noteText, x + pad + 20, ty - 4 + (noteH - 11), alpha(WHITE, note), true);
                g.disableScissor();
                ty += noteH;
            }
        }
        // Grace: a coral bar along the bottom that drains while you can't be hurt yet
        if (s != null && graceLeft > 0) {
            float left = Math.max(0f, (roguedAt + s.grace() * 1000L - now) / (s.grace() * 1000f));
            g.fill(x + 1, y + boxH - 2, x + 1 + Math.round((boxW - 2) * left), y + boxH - 1, 0xFF000000 | CORAL);
        }
        if (dayBar) drawDay(g, x + pad, y + pad + noteH + rows.size() * lh - 3, boxW - pad * 2, mc.level.getDayTime() % 24000L);
    }

    /** The day as a thin sky that changes colour, with the sun or moon riding along it. */
    static void drawDay(GuiGraphics g, int x, int y, int bw, long ticks) {
        // 0 ticks = 6 AM; the bar runs midnight to midnight
        float dayPos = ((ticks + 6000) % 24000) / 24000f;
        for (int i = 0; i < bw; i++) g.fill(x + i, y, x + i + 1, y + 2, 0xFF000000 | sky(i / (float) bw));
        int mx = x + Math.round(dayPos * (bw - 1));
        boolean sun = dayPos > 0.25f && dayPos < 0.77f;
        g.fill(mx - 1, y - 1, mx + 2, y + 3, sun ? 0xFFFFD45E : 0xFFE6ECFF);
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

    /** A small pixel shield, green for Safe Zones and red for the Rogue Lands. */
    static void drawShield(GuiGraphics g, int x, int y, boolean safe) { drawShield(g, x, y, safe, 0f); }

    static void drawShield(GuiGraphics g, int x, int y, boolean safe, float pulse) {
        if (pulse > 0) {
            int halo = ((int) (pulse * 0x70) << 24) | ((safe ? GREEN : RED) & 0xFFFFFF);
            g.fill(x - 2, y - 1, x + 18, y + 17, halo);
        }
        int dark = safe ? 0xFF1F5A33 : 0xFF5A1A1C, main = safe ? 0xFF5FC27E : 0xFFE5484D;
        int[][] rows = {{0, 16}, {0, 16}, {0, 16}, {0, 16}, {0, 16}, {0, 16}, {0, 16}, {0, 16}, {0, 16}, {0, 16}, {2, 14}, {2, 14}, {4, 12}, {4, 12}, {6, 10}, {6, 10}};
        for (int i = 0; i < 16; i++) g.fill(x + rows[i][0], y + i, x + rows[i][1], y + i + 1, dark);
        for (int i = 2; i < 14; i++) {
            int a = Math.max(2, rows[i][0] + 2), b = Math.min(14, rows[i][1] - 2);
            if (b > a) g.fill(x + a, y + i, x + b, y + i + 1, main);
        }
        g.fill(x + 4, y + 4, x + 6, y + 8, 0x99FFFFFF);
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

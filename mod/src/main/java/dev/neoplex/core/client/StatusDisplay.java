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
    // Zone flash when stepping into the Rogue Lands.
    private static Boolean lastSafe;
    private static long flashAt;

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

        if (s == null) { lastSafe = null; bankTarget = Long.MIN_VALUE; }
        else {
            if (Boolean.TRUE.equals(lastSafe) && !s.safe()) flashAt = now;
            lastSafe = s.safe();
        }

        List<List<Seg>> rows = new ArrayList<>();
        List<Seg> whenRow = new ArrayList<>();
        if (overworld) {
            ItemStack icon = seasonIcon(season);
            if (!icon.isEmpty()) whenRow.add(Seg.item(icon));
            if (!season.isEmpty()) whenRow.add(Seg.text(Component.literal(season).withColor(GREY)));
            whenRow.add(Seg.item(CLOCK));
            whenRow.add(Seg.text(Component.literal(clock).withColor(GREY)));
        }
        List<Seg> bankRow = new ArrayList<>();
        if (s != null) {
            bankRow.add(Seg.item(coin()));
            bankRow.add(Seg.text(Component.literal(bankText(s.bank(), now)).withColor(WHITE)));
            if (bankDelta != 0 && now - bankChangedAt < 3000)
                bankRow.add(Seg.text(Component.literal((bankDelta > 0 ? "+" : "−") + String.format(java.util.Locale.ROOT, "%,d", Math.abs(bankDelta)))
                        .withColor(bankDelta > 0 ? GREEN : RED)));
        }
        if (mode == ClientConfig.Mode.COMPACT) {
            List<Seg> row = new ArrayList<>();
            if (s != null) { row.add(Seg.shield(s.safe())); row.addAll(bankRow); }
            if (!whenRow.isEmpty()) row.addAll(whenRow.subList(whenRow.size() - 2, whenRow.size()));
            if (!row.isEmpty()) rows.add(row);
        } else {
            if (s != null) {
                rows.add(List.of(Seg.shield(s.safe()), Seg.text(Component.literal(s.safe() ? "Safe Zone" : "Rogue Lands").withColor(s.safe() ? GREEN : RED))));
                rows.add(bankRow);
                if (!s.debt().isEmpty()) rows.add(List.of(Seg.text(Component.literal("Debt " + s.debt()).withColor(RED))));
            }
            if (!whenRow.isEmpty()) rows.add(whenRow);
        }
        if (rows.isEmpty()) return;

        int gap = 4, pad = 5, lh = 18, strip = 3;
        int w = 0;
        for (List<Seg> r : rows) {
            int rw = 0;
            for (Seg seg : r) rw += seg.width(font) + gap;
            w = Math.max(w, rw - gap);
        }
        int boxW = w + pad * 2 + strip, boxH = rows.size() * lh + pad * 2 - 2;
        int sw = g.guiWidth(), sh = g.guiHeight();
        int ox = ClientConfig.OFFSET_X.get(), oy = ClientConfig.OFFSET_Y.get();
        ClientConfig.Corner c = ClientConfig.CORNER.get();
        int x = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.BOTTOM_LEFT) ? ox : sw - boxW - ox;
        int y = (c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.TOP_RIGHT) ? oy : sh - boxH - oy;
        if (c == ClientConfig.Corner.TOP_RIGHT) y += effectRows(mc); // stay below the potion effect icons

        int stripColor = s == null ? CORAL : s.safe() ? GREEN : RED;
        long since = now - flashAt;
        boolean flashing = s != null && !s.safe() && since < 1800;
        g.fill(x, y, x + boxW, y + boxH, 0x73000000);
        if (flashing && (since / 300) % 2 == 0) g.fill(x, y, x + boxW, y + boxH, 0x40FF3030);
        g.fill(x, y, x + strip, y + boxH, 0xFF000000 | stripColor);

        int ty = y + pad;
        for (List<Seg> r : rows) {
            int tx = x + strip + pad;
            for (Seg seg : r) {
                if (seg.item() != null) g.renderItem(seg.item(), tx, ty);
                else if (seg.shield() != 0) drawShield(g, tx, ty, seg.shield() == 1);
                else g.drawString(font, seg.text(), tx, ty + 4, WHITE, true);
                tx += seg.width(font) + gap;
            }
            ty += lh;
        }
    }

    /** A small pixel shield, green for Safe Zones and red for the Rogue Lands. */
    static void drawShield(GuiGraphics g, int x, int y, boolean safe) {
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

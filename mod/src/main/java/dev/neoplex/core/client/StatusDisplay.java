package dev.neoplex.core.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.StatusPayload;
import dev.neoplex.core.rules.StockMath;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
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
    // Options save a key under this name, so it stays; the language file has the words players see
    static final KeyMapping TOGGLE = new KeyMapping("Neoplex corner display (full, compact, hidden)",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, "Neoplex");
    // J and . are free in the full pack (N is Simple Voice Chat's and the guns mod's)
    static final KeyMapping MENU = new KeyMapping("Neoplex menu",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "Neoplex");

    @EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent
        public static void layers(RegisterGuiLayersEvent e) {
            e.registerAbove(VanillaGuiLayers.SCOREBOARD_SIDEBAR, ResourceLocation.fromNamespaceAndPath(NeoplexCore.MOD_ID, "status"),
                    (g, delta) -> { chatLift = 0; render(g); bossBars = null; });
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) { e.register(TOGGLE); e.register(MENU); }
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
            while (TOGGLE.consumeClick()) {
                ClientConfig.MODE.set(shown() ? ClientConfig.Mode.HIDDEN : ClientConfig.Mode.COMPACT);
                ClientConfig.SPEC.save();
            }
            if (Minecraft.getInstance().level != null) track(ClientStatus.current, net.minecraft.Util.getMillis());
        }

        @SubscribeEvent
        public static void chat(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System e) {
            if (!e.isOverlay() && Minecraft.getInstance().screen instanceof NeoplexScreen s) s.reply(e.getMessage());
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void bossBar(CustomizeGuiOverlayEvent.BossEventProgress e) {
            int mid = e.getGuiGraphics().guiWidth() / 2, half = Math.max(91, Minecraft.getInstance().font.width(e.getBossEvent().getName()) / 2);
            HudSpot.Box b = bossBars;
            bossBars = new HudSpot.Box(b == null ? mid - half : Math.min(b.x0(), mid - half), 0, b == null ? mid + half : Math.max(b.x1(), mid + half), e.getY() + 5);
        }

        @SubscribeEvent
        public static void chatPlace(CustomizeGuiOverlayEvent.Chat e) { // the game divides the move by the chat's own scale
            if (chatLift > 0) e.setPosY(e.getPosY() - (int) Math.round(chatLift * Minecraft.getInstance().gui.getChat().getScale()));
        }

        @SubscribeEvent
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut e) { ClientStatus.current = null; ClientStatus.outskirts = ""; }
    }

    // Bank animation: the shown number eases toward the real one.
    private static long bankTarget = Long.MIN_VALUE, bankShownFrom;
    private static long bankChangedAt;
    private static String bankSuffix = "";

    /** The bank text as it should look right now, counting toward the latest balance: what's in it, less what is owed. */
    static String bankText(String bank, String debt, long now) {
        java.util.regex.Matcher in = AMOUNT.matcher(bank), owed = AMOUNT.matcher(debt);
        if (!in.find()) return bank;
        boolean below = owed.find();
        long value = StockMath.whole(in.group(1)) - (below ? StockMath.whole(owed.group(1)) : 0);
        bankSuffix = below ? owed.group(2) : in.group(2);
        if (bankTarget == Long.MIN_VALUE) { bankTarget = value; bankShownFrom = value; }
        else if (value != bankTarget) {
            bankShownFrom = shownBank(now);
            bankTarget = value;
            bankChangedAt = now;
        }
        return StockMath.cents(String.format(java.util.Locale.ROOT, "%,d", shownBank(now)) + bankSuffix);
    }

    private static final java.util.regex.Pattern AMOUNT = java.util.regex.Pattern.compile("^([\\d,]{1,20})(.*)$");

    static long shownBank(long now) {
        double t = Math.min(1.0, (now - bankChangedAt) / 600.0);
        t = 1 - (1 - t) * (1 - t); // ease out
        return Math.round(bankShownFrom + (bankTarget - bankShownFrom) * t);
    }

    static final int INK = 0xFFFFFFFF, SAFE_INK = 0xFF7ED69B, ROGUE_INK = 0xFFFF6B5E, OUTSKIRTS_INK = 0xFFFFE27A;

    /** Season colours: main, dark, light. */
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

    static boolean shown() { return ClientConfig.MODE.get() != ClientConfig.Mode.HIDDEN; }

    /** Three quiet rows, flush with the screen edge: the time with the season and day, a zone dot with the zone, then the bank. */
    static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!shown() || mc.level == null || mc.player == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        long now = net.minecraft.Util.getMillis();
        StatusPayload s = ClientStatus.current;
        flash(g, now);
        Font font = mc.font;
        boolean overworld = mc.level.dimension() == Level.OVERWORLD; // seasons and the clock only mean something there
        String clock = overworld ? time(mc.level) : "";
        String key = overworld ? seasonKey(season(mc.level)) : "none";
        int[] sc = seasonColors(key);
        if (s == null) bankTarget = Long.MIN_VALUE;
        String money = s == null ? "" : bankText(s.bank(), s.debt(), now); // one number, "-47.00 Plex" in red below zero

        String line1 = overworld ? seasonDay(mc.level) : dimensionName(mc.level);
        int gl = s == null ? 0 : graceLeft(s, now);
        String zone = s == null ? "" : (s.safe() ? "Safe Zone" : outskirts(s) ? "Outskirts" : "Rogue Lands") + (gl > 0 ? " (" + gl + ")" : "");
        int w1 = (overworld ? 14 : 0) + font.width(line1) + (clock.isEmpty() ? 0 : 6 + font.width(clock));
        int w2 = s == null ? 0 : 9 + font.width(zone);
        int w3 = s == null ? 0 : 9 + font.width(money);
        int w = Math.max(w1, Math.max(w2, w3));
        if (w <= 0) return;
        int rows = s == null ? 1 : 3, h = rows * 11;
        int sw = g.guiWidth(), shh = g.guiHeight();
        int ox = ClientConfig.OFFSET_X.get(), oy = ClientConfig.OFFSET_Y.get();
        ClientConfig.Corner c = ClientConfig.CORNER.get();
        boolean left = c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.BOTTOM_LEFT;
        boolean top = c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.TOP_RIGHT;
        if (!top && mc.screen instanceof ChatScreen) return; // the line you type on runs along the bottom
        List<HudSpot.Box> others = taken(mc, sw, shh);
        var chat = mc.gui.getChat();
        if (top) others.add(new HudSpot.Box(0, shh - 40 - (float) (ChatComponent.getHeight(mc.options.chatHeightUnfocused().get()) * chat.getScale()), chat.getWidth() + 12, shh - 40)); // for the bottom corners the chat moves up instead
        int[] move = HudSpot.place(sw, shh, left, top, ox, oy, s == null ? new int[] {w1} : new int[] {w1, w2, w3}, 11, others);
        ox += move[0];
        int y = top ? oy + move[1] : shh - h - oy - move[1];
        if (!top && (left ? ox : sw - ox - w) < chat.getWidth() + 12) chatLift = Math.max(0, shh - 40 - (y - 2)); // chat sits on top of it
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
        dot(g, x + 1, y + 13, s);
        g.drawString(font, zone, x + 9, y + 12, ink(s), true);
        x = left ? ox : sw - ox - w3;
        coinMark(g, x + 1, y + 24);
        g.drawString(font, money, x + 9, y + 23, money.startsWith("-") ? ROGUE_INK : INK, true);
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

    /** The server names open land near someone's Safe Zone "Outskirts": PvP is on, but strangers can't build there. */
    static boolean outskirts(StatusPayload s) { return !s.safe() && "Outskirts".equals(s.place()); }

    static int ink(StatusPayload s) { return s.safe() ? SAFE_INK : outskirts(s) ? OUTSKIRTS_INK : ROGUE_INK; }

    /** A small round dot: green in a Safe Zone, yellow in the Outskirts, red in the Rogue Lands. */
    static void dot(GuiGraphics g, int x, int y, StatusPayload s) {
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

    private static Boolean wasSafe = null;
    private static boolean wasGrace = false;
    private static long roguedAt = 0; // 0, not MIN_VALUE: now - MIN_VALUE overflows
    private static long flashAt = -100_000L;
    private static boolean flashGreen = true;

    /** Watches for zone changes every tick, also while the display is hidden, so nothing old plays when it comes back. */
    static void track(StatusPayload s, long now) {
        if (s == null) { wasSafe = null; wasGrace = false; return; }
        boolean left = Boolean.TRUE.equals(wasSafe) && !s.safe();
        if (left) roguedAt = now;
        boolean inGrace = (left || Boolean.FALSE.equals(wasSafe)) && graceLeft(s, now) > 0;
        if (Boolean.FALSE.equals(wasSafe) && s.safe()) { flashAt = now; flashGreen = true; }
        if (wasGrace && !inGrace && !s.safe()) { flashAt = now; flashGreen = false; }
        wasSafe = s.safe();
        wasGrace = inGrace;
    }

    /** A very light flash around the screen edge: green on walking into a Safe Zone, red when the grace period runs out. */
    static void flash(GuiGraphics g, long now) {
        long t = now - flashAt;
        if (t < 0 || t > 1400) return;
        float a = t < 200 ? t / 200f : 1f - (t - 200) / 1200f;
        int peak = Math.round(a * 0x38);
        int rgb = flashGreen ? 0x3FAE62 : 0xD9453D;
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

    private static HudSpot.Box bossBars; // drawn just before the display each frame
    private static int chatLift;

    /** What else is on the screen near the corners, in GUI pixels. */
    private static List<HudSpot.Box> taken(Minecraft mc, int sw, int sh) {
        List<HudSpot.Box> t = new ArrayList<>();
        if (MapBox.now() != null) t.add(MapBox.now());
        if (bossBars != null) t.add(bossBars);
        int good = 0, bad = 0; // effect icons: beneficial ones on top, harmful ones under them
        for (var e : mc.player.getActiveEffects()) if (e.showIcon()) { if (e.getEffect().value().isBeneficial()) good++; else bad++; }
        if (good > 0) t.add(new HudSpot.Box(sw - 25 * good, 0, sw, 26));
        if (bad > 0) t.add(new HudSpot.Box(sw - 25 * bad, 26, sw, 52));
        // the hotbar with the hearts and food over it, the line of text above those, and what's beside the hotbar
        int mid = sw / 2, bars = mc.gameMode != null && mc.gameMode.canHurtPlayer() ? Math.max(mc.gui.leftHeight, mc.gui.rightHeight) : 22;
        t.add(new HudSpot.Box(mid - 91, sh - Math.max(76, bars + 17), mid + 91, sh));
        boolean rightHanded = mc.player.getMainArm() == HumanoidArm.RIGHT;
        if (!mc.player.getOffhandItem().isEmpty()) t.add(rightHanded ? new HudSpot.Box(mid - 120, sh - 23, mid - 91, sh) : new HudSpot.Box(mid + 91, sh - 23, mid + 120, sh));
        if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) t.add(rightHanded ? new HudSpot.Box(mid + 91, sh - 20, mid + 115, sh) : new HudSpot.Box(mid - 115, sh - 20, mid - 91, sh));
        HudSpot.Box mic = voiceIcon(sw, sh);
        if (mic != null) t.add(mic);
        return t;
    }

    private static Object voiceConfig;
    private static Method voiceGet;
    private static boolean voiceLooked;

    /** Simple Voice Chat's microphone, which comes and goes while you talk: its spot stays free all the time. Read by reflection so it isn't required. */
    private static HudSpot.Box voiceIcon(int sw, int sh) {
        try {
            if (!voiceLooked) {
                voiceLooked = true;
                voiceConfig = Class.forName("de.maxhenkel.voicechat.VoicechatClient").getField("CLIENT_CONFIG").get(null);
                voiceGet = Class.forName("de.maxhenkel.voicechat.configbuilder.entry.ConfigEntry").getMethod("get");
            }
            if (voiceConfig == null || !(Boolean) voice("showHudIcons") || (Boolean) voice("hideIcons")) return null;
            int x = (Integer) voice("hudIconPosX"), y = (Integer) voice("hudIconPosY");
            float size = 16 * ((Number) voice("hudIconScale")).floatValue();
            if (x < 0) x += sw;
            if (y < 0) y += sh;
            return new HudSpot.Box(x, y, x + size, y + size);
        } catch (Throwable t) {
            voiceConfig = null;
            return null;
        }
    }

    private static Object voice(String name) throws ReflectiveOperationException { return voiceGet.invoke(voiceConfig.getClass().getField(name).get(voiceConfig)); }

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

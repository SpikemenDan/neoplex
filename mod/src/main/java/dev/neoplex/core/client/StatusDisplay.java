package dev.neoplex.core.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.StatusPayload;
import dev.neoplex.core.rules.PlexSign;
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

    @EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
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
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut e) {
            ClientStatus.current = null;
            ClientStatus.outskirts = "";
            ClientStatus.purse = null;
            ClientStatus.menu = null;
            ClientStatus.lectern = null;
            ClientStatus.marketInfo.clear();
            ClientStatus.selection = dev.neoplex.core.net.SelectionPayload.EMPTY;
            ClientStatus.selectionMarking = false;
            SelectionRenderer.reset();
            SafeShimmer.reset();
            TerrainMap.reset();
            LandMap.reset();
        }
    }

    // Bank animation: the shown number eases toward the real one.
    private static long bankTarget = Long.MIN_VALUE, bankShownFrom;
    private static long bankChangedAt;
    private static String bankSuffix = "";
    private static long bankDelta; // what came in or went out lately
    // Big size: a note about a new place shows for a moment
    private static final long NOTE_MS = 4000;
    private static String lastPlace;
    private static long placeAt = -100_000L;

    /** The bank text as it should look right now, counting toward the latest balance: what's in it, less what is owed. */
    static String bankText(String bank, String debt, long now) {
        java.util.regex.Matcher in = AMOUNT.matcher(bank), owed = AMOUNT.matcher(debt);
        if (!in.find()) return bank;
        boolean below = owed.find();
        long value = StockMath.whole(in.group(1)) - (below ? StockMath.whole(owed.group(1)) : 0);
        bankSuffix = below ? owed.group(2) : in.group(2);
        if (bankTarget == Long.MIN_VALUE) { bankTarget = value; bankShownFrom = value; bankDelta = 0; }
        else if (value != bankTarget) {
            bankShownFrom = shownBank(now);
            bankDelta = value - bankTarget + (now - bankChangedAt < 2500 ? bankDelta : 0);
            bankTarget = value;
            bankChangedAt = now;
        }
        return String.format(java.util.Locale.ROOT, "%,d", shownBank(now)) + bankSuffix;
    }

    private static final java.util.regex.Pattern AMOUNT = java.util.regex.Pattern.compile("^([\\d,]{1,20})(.*)$");

    static long shownBank(long now) {
        double t = Math.min(1.0, (now - bankChangedAt) / 600.0);
        t = 1 - (1 - t) * (1 - t); // ease out
        return Math.round(bankShownFrom + (bankTarget - bankShownFrom) * t);
    }

    static final int INK = 0xFFFFFFFF, SAFE_INK = 0xFF7ED69B, ROGUE_INK = 0xFFFF6B5E, OUTSKIRTS_INK = 0xFFFFE27A, SOFT_INK = 0xFFD0D0D0;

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

    /** Two sizes, both flush with the screen edge and clear of what else is on the screen. The player picks the size and the corner in the menu. */
    static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!shown() || mc.level == null || mc.player == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        long now = net.minecraft.Util.getMillis();
        StatusPayload s = ClientStatus.current;
        flash(g, now);
        ClientConfig.Corner c = ClientConfig.CORNER.get();
        boolean left = c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.BOTTOM_LEFT, top = c == ClientConfig.Corner.TOP_LEFT || c == ClientConfig.Corner.TOP_RIGHT;
        if (!top && mc.screen instanceof ChatScreen) return; // the line you type on runs along the bottom
        boolean overworld = mc.level.dimension() == Level.OVERWORLD; // seasons and the clock only mean something there
        String key = overworld ? seasonKey(season(mc.level)) : "none";
        if (s == null) bankTarget = Long.MIN_VALUE;
        String money = s == null ? "" : PlexSign.balance(bankText(s.bank(), s.debt(), now)); // one number, "-47<sign>" in red below zero
        int gl = s == null ? 0 : graceLeft(s, now);
        int color = 0xFF000000 | (seasonColors(key)[2] & 0xFFFFFF);
        if (ClientConfig.SIZE.get() == ClientConfig.Size.BIG) big(g, mc, s, left, top, overworld, key, color, money, gl, now);
        else compact(g, mc, s, left, top, overworld, key, color, money, gl);
    }

    /** Where the display's top edge goes, and how far from the side it starts. The chat moves up over a display in a bottom corner. */
    private static int[] spot(GuiGraphics g, Minecraft mc, boolean left, boolean top, int[][] rows, List<HudSpot.Box> others) {
        int sw = g.guiWidth(), sh = g.guiHeight(), ox = ClientConfig.OFFSET_X.get(), oy = ClientConfig.OFFSET_Y.get();
        others.addAll(taken(mc, sw, sh));
        var chat = mc.gui.getChat();
        if (top) others.add(new HudSpot.Box(0, sh - 40 - (float) (ChatComponent.getHeight(mc.options.chatHeightUnfocused().get()) * chat.getScale()), chat.getWidth() + 12, sh - 40)); // for the bottom corners the chat moves up instead
        int[] move = HudSpot.place(sw, sh, left, top, ox, oy, rows, others);
        return new int[] {ox + move[0], oy + move[1]};
    }

    private static void liftChat(GuiGraphics g, Minecraft mc, boolean left, int x, int w, int y) {
        if ((left ? x : g.guiWidth() - x - w) < mc.gui.getChat().getWidth() + 12) chatLift = Math.max(0, g.guiHeight() - 40 - (y - 2));
    }

    /** Three quiet rows: the time with the season and day, a zone dot with the zone, then the bank. */
    private static void compact(GuiGraphics g, Minecraft mc, StatusPayload s, boolean left, boolean top, boolean overworld, String key, int color, String money, int gl) {
        Font font = mc.font;
        String clock = overworld ? time(mc.level) : "", line1 = overworld ? seasonDay(mc.level) : dimensionName(mc.level);
        String zone = s == null ? "" : (s.safe() ? "Safe Zone" : outskirts(s) ? "Outskirts" : "Rogue Lands") + (gl > 0 ? " (" + gl + ")" : "");
        int w1 = (overworld ? 14 : 0) + font.width(line1) + (clock.isEmpty() ? 0 : 6 + font.width(clock)), w2 = 9 + font.width(zone), w3 = 13 + font.width(money);
        int[][] rows = s == null ? new int[][] {{w1, 11}} : new int[][] {{w1, 11}, {w2, 11}, {w3, 11}};
        int[] at = spot(g, mc, left, top, rows, new ArrayList<>());
        int sw = g.guiWidth(), ox = at[0], y = top ? at[1] : g.guiHeight() - rows.length * 11 - at[1];
        if (!top) liftChat(g, mc, left, ox, Math.max(w1, s == null ? 0 : Math.max(w2, w3)), y);
        // time first, then the season's icon and "Summer, Day 9"
        int x = left ? ox : sw - ox - w1;
        if (!clock.isEmpty()) { g.drawString(font, clock, x, y + 1, INK, true); x += font.width(clock) + 6; }
        if (overworld) { rosette(g, key, x, y - 1, 11); x += 14; }
        g.drawString(font, line1, x, y + 1, color, true);
        if (s == null) return;
        x = left ? ox : sw - ox - w2;
        dot(g, x + 1, y + 13, s);
        g.drawString(font, zone, x + 9, y + 12, ink(s), true);
        x = left ? ox : sw - ox - w3;
        coinMark(g, x, y + 21, 10);
        g.drawString(font, money, x + 13, y + 23, money.startsWith("-") ? ROGUE_INK : INK, true);
    }

    /** The season in big letters with its day, a big clock, the land's own name (and for a moment whose it is), then the bank with what came in or went out. */
    private static void big(GuiGraphics g, Minecraft mc, StatusPayload s, boolean left, boolean top, boolean overworld, String key, int color, String money, int gl, long now) {
        Font font = mc.font, clockFont = MenuFont.at(1.5f);
        String season = overworld ? season(mc.level) : dimensionName(mc.level);
        if (season.endsWith(" · ")) season = season.substring(0, season.length() - 3);
        Component title = Component.literal((season.isEmpty() ? "Overworld" : season).toUpperCase(java.util.Locale.ROOT)).withStyle(st -> st.withFont(NeoplexScreen.BUNGEE));
        int seasonDay = overworld ? seasonDayNumber(mc.level) : 0;
        String day = !overworld ? "" : "Day " + (seasonDay > 0 ? seasonDay : mc.level.getDayTime() / 24000L + 1), clock = overworld ? time(mc.level) : "";
        String place = s == null ? "" : s.place() + (gl > 0 ? " (" + gl + ")" : "");
        int titleW = font.width(title), w1 = 22 + titleW + (day.isEmpty() ? 0 : 7 + font.width(day)), w2 = Math.round(clockFont.width(clock) * 1.5f), w3 = 9 + font.width(place), w4 = 14 + font.width(money);
        List<int[]> r = new ArrayList<>();
        r.add(new int[] {w1, 20});
        if (overworld) r.add(new int[] {w2, 18});
        if (s != null) { r.add(new int[] {w3, 13}); r.add(new int[] {w4, 11}); }
        List<HudSpot.Box> others = new ArrayList<>();
        int[] at = spot(g, mc, left, top, r.toArray(int[][]::new), others);
        int sw = g.guiWidth(), sh = g.guiHeight(), ox = at[0];
        // the note folds out under the land's name, where there's room for it
        String text = s == null || gl > 0 ? "" : s.safe() ? "Safe Zone" + (s.owner().isEmpty() ? "" : " · " + s.owner()) : outskirts(s) ? "PvP on · only " + s.owner() + " can build" : "Anything goes";
        long since = now - placeAt;
        float note = text.isEmpty() || since >= NOTE_MS ? 0f : since < 250 ? since / 250f : since < NOTE_MS - 400 ? 1f : (NOTE_MS - since) / 400f;
        if (note > 0) {
            r.add(r.size() - 1, new int[] {9 + font.width(text), 12});
            if (!HudSpot.free(sw, sh, left, top, ox, at[1], r.toArray(int[][]::new), others)) note = 0;
            r.remove(r.size() - 2);
        }
        int noteH = Math.round(note * 12), y = top ? at[1] : sh - at[1] - noteH - HudSpot.height(r.toArray(int[][]::new), 0, r.size());
        if (!top) liftChat(g, mc, left, ox, r.stream().mapToInt(q -> q[0]).max().orElse(0), y);

        int x = left ? ox : sw - ox - w1;
        rosette(g, key, x, y, 18);
        g.drawString(font, title, x + 22, y + 5, color, true);
        if (!day.isEmpty()) g.drawString(font, day, x + 29 + titleW, y + 5, SOFT_INK, true);
        y += 20;
        if (overworld) {
            g.pose().pushPose();
            g.pose().translate(left ? ox : sw - ox - w2, y + 1, 0);
            g.pose().scale(1.5f, 1.5f, 1f);
            g.drawString(clockFont, clock, 0, 0, INK, true);
            g.pose().popPose();
            y += 18;
        }
        if (s == null) return;
        float t = Math.max(0f, Math.min(1f, since / 300f)), slide = (1 - t) * (1 - t) * (1 - t); // a new place slides in from the screen edge
        x = left ? ox : sw - ox - w3;
        g.pose().pushPose();
        g.pose().translate(left ? -slide * 24 : slide * 24, 0, 0);
        dot(g, x + 1, y + 2, s);
        g.drawString(font, place, x + 9, y + 1, alpha(ink(s), 1f - slide), true);
        g.pose().popPose();
        y += 13;
        if (noteH > 0) {
            g.enableScissor(0, y - 1, sw, y - 1 + noteH);
            g.drawString(font, text, left ? ox + 9 : sw - ox - font.width(text), y - 1 + noteH - 12, alpha(SOFT_INK, note), true);
            g.disableScissor();
            y += noteH;
        }
        x = left ? ox : sw - ox - w4;
        coinMark(g, x, y - 1, 11);
        g.drawString(font, money, x + 14, y + 1, money.startsWith("-") ? ROGUE_INK : INK, true);
        if (bankDelta != 0 && now - bankChangedAt < 2500) {
            float a = (now - bankChangedAt) / 2500f;
            String d = (bankDelta > 0 ? "+" : "-") + String.format(java.util.Locale.ROOT, "%,d", Math.abs(bankDelta));
            g.drawString(font, d, left ? x + w4 + 6 : x - 5 - font.width(d), y + 1, alpha(bankDelta > 0 ? SAFE_INK : ROGUE_INK, 1f - a * a), true);
        }
    }

    private static void rosette(GuiGraphics g, String key, int x, int y, int size) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(hud("rosette_" + key), x, y, size, size, 0, 0, 64, 64, 64, 64);
    }

    private static int alpha(int rgb, float a) { return Math.max(8, Math.min(255, Math.round(a * 255))) << 24 | rgb & 0xFFFFFF; } // the game draws text with almost no alpha as solid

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

    /** Stylish minted gold Plex coin medallion beside the bank balance. */
    static void coinMark(GuiGraphics g, int x, int y, int size) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(hud("plex_coin"), x, y, size, size, 0, 0, 64, 64, 64, 64);
    }

    private static Boolean wasSafe = null;
    private static boolean wasGrace = false;
    private static long roguedAt = 0; // 0, not MIN_VALUE: now - MIN_VALUE overflows
    private static long flashAt = -100_000L;
    private static boolean flashGreen = true;

    /** Watches for zone changes every tick, also while the display is hidden, so nothing old plays when it comes back. */
    static void track(StatusPayload s, long now) {
        if (s == null) { wasSafe = null; wasGrace = false; lastPlace = null; return; }
        if (lastPlace != null && !lastPlace.equals(s.place())) placeAt = now;
        lastPlace = s.place();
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
    private static HudSpot.Box voiceCache;
    private static long voiceAt = Long.MIN_VALUE;
    private static int voiceSw = -1, voiceSh = -1;

    /** Simple Voice Chat's microphone, which comes and goes while you talk: its spot stays free all the time. Read by reflection so it isn't required. */
    private static HudSpot.Box voiceIcon(int sw, int sh) {
        long now = net.minecraft.Util.getMillis();
        if (sw == voiceSw && sh == voiceSh && now - voiceAt < 1000 && now >= voiceAt) return voiceCache;
        voiceAt = now;
        voiceSw = sw;
        voiceSh = sh;
        try {
            if (!voiceLooked) {
                voiceLooked = true;
                voiceConfig = Class.forName("de.maxhenkel.voicechat.VoicechatClient").getField("CLIENT_CONFIG").get(null);
                voiceGet = Class.forName("de.maxhenkel.voicechat.configbuilder.entry.ConfigEntry").getMethod("get");
            }
            if (voiceConfig == null || !(Boolean) voice("showHudIcons") || (Boolean) voice("hideIcons")) return voiceCache = null;
            int x = (Integer) voice("hudIconPosX"), y = (Integer) voice("hudIconPosY");
            float size = 16 * ((Number) voice("hudIconScale")).floatValue();
            if (x < 0) x += sw;
            if (y < 0) y += sh;
            return voiceCache = new HudSpot.Box(x, y, x + size, y + size);
        } catch (Throwable t) {
            voiceConfig = null;
            return voiceCache = null;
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

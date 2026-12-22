package dev.neoplex.core.market;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.rules.ChartRaster;
import dev.neoplex.core.rules.Series;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Price charts drawn on vanilla map items, so players need no client mod. Each player has one chart map that is
 * redrawn every time they ask for a chart; holding it shows the chart.
 */
public final class ChartMap {

    public enum Range {
        DAY("24 hours", "24H AGO"), WEEK("7 days", "7D AGO"), ALL("all time", "START");
        public final String label, axis;
        Range(String label, String axis) { this.label = label; this.axis = axis; }

        public static Range parse(String s) {
            return switch (s.toLowerCase(Locale.ROOT)) {
                case "7d", "week", "7days" -> WEEK;
                case "all", "alltime", "all-time" -> ALL;
                default -> DAY;
            };
        }
    }

    private static final byte[] PALETTE = {
            MapColor.SNOW.getPackedId(MapColor.Brightness.HIGH),          // background
            MapColor.COLOR_LIGHT_GRAY.getPackedId(MapColor.Brightness.HIGH), // grid
            MapColor.COLOR_BLACK.getPackedId(MapColor.Brightness.HIGH),   // text and axes
            MapColor.EMERALD.getPackedId(MapColor.Brightness.LOW),        // rising line
            MapColor.COLOR_RED.getPackedId(MapColor.Brightness.HIGH),     // falling line
            MapColor.COLOR_BLUE.getPackedId(MapColor.Brightness.HIGH),    // flat line
    };

    /** Draws the chart for {@code key} (an item id, ECONOMY or VOLUME) and puts the chart map in the player's hands. */
    public static void show(ServerPlayer player, String key, String name, Range range) {
        MinecraftServer server = player.getServer();
        PPData d = PPData.get(server);
        boolean volume = key.equals(PriceHistory.VOLUME);
        boolean economy = key.equals(PriceHistory.ECONOMY);
        double now = volume ? 0 : economy ? PriceHistory.index(server)
                : key.startsWith(PriceHistory.MONEY) ? PriceHistory.moneyNow(server, key) : PriceBook.unitValue(server, key);

        Series s = (range == Range.ALL ? d.daily : d.hourly).get(key);
        double unitMillis = range == Range.ALL ? 86_400_000d : 3_600_000d;
        double tNow = System.currentTimeMillis() / unitMillis;
        double tStart;
        if (range == Range.DAY) tStart = PriceHistory.hourNow() - 24;
        else if (range == Range.WEEK) tStart = PriceHistory.hourNow() - PriceHistory.HOURS_KEPT;
        else tStart = s != null && s.size() > 0 ? Math.min(s.bucket(0), Math.floor(tNow) - 1) : Math.floor(tNow) - 1;

        List<double[]> pts = new ArrayList<>();
        if (volume) {
            // Money traded per bucket; empty buckets are zero.
            long first = (long) Math.ceil(tStart), last = (long) Math.floor(tNow);
            for (long b = first; b <= last; b++) pts.add(new double[]{b + 0.5, 0});
            if (s != null) for (int i = 0; i < s.size(); i++) {
                long b = s.bucket(i);
                if (b >= first && b <= last) pts.get((int) (b - first))[1] = s.value(i);
            }
        } else {
            if (s != null) {
                double before = s.at((long) Math.floor(tStart));
                if (s.size() > 0 && s.bucket(0) < tStart && !Double.isNaN(before)) pts.add(new double[]{tStart, before});
                for (int i = 0; i < s.size(); i++) if (s.bucket(i) >= tStart) pts.add(new double[]{s.bucket(i) + 0.5, s.value(i)});
            }
            if (pts.isEmpty()) pts.add(new double[]{tStart, now}); // never traded: a flat line at today's value
            pts.add(new double[]{tNow, now});
        }

        double[] ts = new double[pts.size()], vs = new double[pts.size()];
        for (int i = 0; i < pts.size(); i++) { ts[i] = pts.get(i)[0]; vs[i] = pts.get(i)[1]; }
        String footer;
        if (volume) {
            double total = 0;
            for (double v : vs) total += v;
            footer = "TOTAL " + ChartRaster.compact(total);
        } else {
            double first = vs[0], change = first > 0 ? 100 * (now - first) / first : 0;
            footer = "NOW " + ChartRaster.compact(now) + "  " + (change >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f%%", change);
        }
        byte[] px = ChartRaster.draw(name + " " + (range == Range.DAY ? "24H" : range == Range.WEEK ? "7D" : "ALL"),
                ts, vs, tStart, tNow, range.axis, footer);

        MapId id = mapFor(player);
        MapItemSavedData map = server.overworld().getMapData(id);
        for (int y = 0; y < ChartRaster.SIZE; y++)
            for (int x = 0; x < ChartRaster.SIZE; x++)
                map.setColor(x, y, PALETTE[px[y * ChartRaster.SIZE + x]]);

        give(player, id, name + " (" + range.label + ")", footer);
    }

    private static MapId mapFor(ServerPlayer player) {
        ServerLevel level = player.getServer().overworld();
        PPData d = PPData.get(player.getServer());
        PlayerRecord r = d.player(player.getUUID());
        if (r.chartMapId >= 0 && level.getMapData(new MapId(r.chartMapId)) != null) return new MapId(r.chartMapId);
        MapId id = level.getFreeMapId();
        level.setMapData(id, MapItemSavedData.createForClient((byte) 0, true, Level.OVERWORLD));
        r.chartMapId = id.id();
        d.setDirty();
        return id;
    }

    /** Hands over the chart map: reuses one already carried, else the main hand if empty, else the inventory. */
    private static void give(ServerPlayer player, MapId id, String title, String footer) {
        var inv = player.getInventory();
        ItemStack stack = null;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.FILLED_MAP) && id.equals(s.get(DataComponents.MAP_ID))) { stack = s; break; }
        }
        boolean fresh = stack == null;
        if (fresh) {
            stack = new ItemStack(Items.FILLED_MAP);
            stack.set(DataComponents.MAP_ID, id);
        }
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Chart: " + title).withStyle(dev.neoplex.core.Theme.ACCENT).withStyle(st -> st.withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(footer).withStyle(ChatFormatting.GRAY).withStyle(st -> st.withItalic(false)))));
        if (fresh) {
            if (player.getMainHandItem().isEmpty()) player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            else if (!inv.add(stack)) player.drop(stack, false);
        }
        player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(dev.neoplex.core.Theme.msg("Chart: " + title + ". " + footer.toLowerCase(Locale.ROOT)
                + ". Hold the chart map to see it.").withStyle(dev.neoplex.core.Theme.ACCENT));
    }

    private ChartMap() {}
}

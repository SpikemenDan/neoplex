package dev.neoplex.core.market;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.IItemHandler;
import dev.neoplex.core.rules.ShipMath;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The outside market. Once a day a share of each item's market stock becomes the daily shipment. Players haul goods
 * however they like (trains, silos, vaults) to a dock: a container at a trade port that the government registered to
 * one player. Goods on today's shipment unloaded into a dock ship to the Mainland: the dock's owner gets the
 * commission and the government the rest, both new money. Whatever isn't delivered by the end of the day ships by
 * itself from the market at half price, all to the government. How goods get to the dock is up to the players.
 */
public final class Shipping {

    private static CompoundTag root(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (!d.extra.contains("shipping")) d.extra.put("shipping", new CompoundTag());
        return d.extra.getCompound("shipping");
    }

    private static CompoundTag sub(MinecraftServer server, String key) {
        CompoundTag r = root(server);
        if (!r.contains(key)) r.put(key, new CompoundTag());
        return r.getCompound(key);
    }

    // ---- Trade ports ----

    public static String addPort(MinecraftServer server, String name, ServerPlayer at, int radius) {
        CompoundTag p = new CompoundTag();
        p.putString("pos", Warehouse.key(at.level(), at.blockPosition()));
        p.putInt("r", radius);
        sub(server, "ports").put(name, p);
        PPData.get(server).setDirty();
        return "Trade port " + name + " set here (radius " + radius + ", pays " + pct(payRate(at.blockPosition())) + " of cargo value).";
    }

    public static String retirePort(MinecraftServer server, String name) {
        CompoundTag ports = sub(server, "ports");
        if (!ports.contains(name)) return "No trade port called " + name + ".";
        int days = Config.PORT_RETIRE_DAYS.get();
        ports.getCompound(name).putLong("retireAt", System.currentTimeMillis() + days * 86_400_000L);
        PPData.get(server).setDirty();
        server.getPlayerList().broadcastSystemMessage(dev.neoplex.core.Theme.msg("[Shipping] Trade port " + name + " closes in " + days + " days. Use the new port."), false);
        return "Trade port " + name + " keeps working for " + days + " more days.";
    }

    public static String removePort(MinecraftServer server, String name) {
        CompoundTag ports = sub(server, "ports");
        if (!ports.contains(name)) return "No trade port called " + name + ".";
        ports.remove(name);
        PPData.get(server).setDirty();
        return "Trade port " + name + " removed.";
    }

    public static String listPorts(MinecraftServer server) {
        CompoundTag ports = sub(server, "ports");
        if (ports.isEmpty()) return "No trade ports yet. An admin marks one with /ppadmin port add <name>.";
        StringBuilder b = new StringBuilder("Trade ports:");
        long now = System.currentTimeMillis();
        for (String n : ports.getAllKeys()) {
            CompoundTag p = ports.getCompound(n);
            BlockPos pos = Warehouse.pos(p.getString("pos"));
            long retire = p.getLong("retireAt");
            b.append("\n  ").append(n).append(" at ").append(pos.getX()).append(", ").append(pos.getZ())
                    .append(", pays ").append(pct(payRate(pos)))
                    .append(retire == 0 ? "" : retire > now ? ", closing in " + Math.max(1, (retire - now) / 86_400_000L) + " day(s)" : ", closed");
        }
        return b.toString();
    }

    /** The working port that covers this position, or null. */
    public static String portAt(MinecraftServer server, net.minecraft.world.level.Level level, BlockPos at) {
        CompoundTag ports = sub(server, "ports");
        long now = System.currentTimeMillis();
        for (String n : ports.getAllKeys()) {
            CompoundTag t = ports.getCompound(n);
            long retire = t.getLong("retireAt");
            if (retire != 0 && retire <= now) continue;
            String key = t.getString("pos");
            if (!key.startsWith(level.dimension().location() + "|")) continue;
            BlockPos pos = Warehouse.pos(key);
            int r = t.getInt("r");
            if (at.distSqr(pos) <= (double) r * r) return n;
        }
        return null;
    }

    /** Hauling pay as a share of cargo value: the minimum at the launch border, rising with distance, up to the maximum. */
    public static double payRate(BlockPos port) {
        double dist = Math.max(Math.abs(port.getX()), Math.abs(port.getZ()));
        return dev.neoplex.core.rules.ShipMath.payRate(dist, Config.LAUNCH_BORDER.get(), Config.HAUL_PAY_MIN.get(), Config.HAUL_PAY_MAX.get());
    }

    private static String pct(double r) { return String.format(Locale.ROOT, "%.0f%%", r * 100); }

    // ---- The daily shipment ----

    public static Map<String, Long> manifest(MinecraftServer server) {
        Map<String, Long> m = new TreeMap<>();
        CompoundTag t = sub(server, "manifest");
        for (String k : t.getAllKeys()) if (t.getLong(k) > 0) m.put(k, t.getLong(k));
        return m;
    }

    /** Once a minute: at the start of each day, ship what's left, drop late cargo and set the new shipment. */
    public static void tick(MinecraftServer server) {
        CompoundTag r = root(server);
        long today = PriceHistory.dayNow();
        if (r.getLong("day") == today && r.contains("day")) return;
        boolean first = !r.contains("day");
        r.putLong("day", today);
        PPData.get(server).setDirty();
        if (!first) newDay(server, today);
        else setManifest(server);
    }

    /** Runs the day change now (admin and tests). */
    public static String newDay(MinecraftServer server, long today) {
        long shipped = autoShip(server);
        int items = setManifest(server);
        return "Shipped " + shipped + " undelivered item(s) automatically and set a new shipment of " + items + " item type(s).";
    }

    /** Ships what wasn't delivered, from the market at half price, all to the government. Returns items removed. */
    private static long autoShip(MinecraftServer server) {
        long total = 0, value = 0;
        double mainland = EconomyDaily.mainlandRate(server);
        for (Map.Entry<String, Long> e : manifest(server).entrySet()) {
            Warehouse.refresh(server);
            long before = Warehouse.stock(e.getKey());
            long n = 0;
            for (ItemStack s : Warehouse.extract(server, e.getKey(), e.getValue())) n += s.getCount();
            if (n <= 0) continue;
            // Valued as if sold at the stock they were taken from, at the Mainland rate; the Mainland's own traders pay half.
            value += (long) Math.floor(dev.neoplex.core.rules.StockMath.sellValue(Warehouse.targetPrice(e.getKey()), Warehouse.target(e.getKey()),
                    Config.EMPTY_PRICE_MULTIPLIER.get(), before - n, n) * mainland * Config.AUTO_SHIP_SHARE.get());
            Warehouse.stockMoved(server, e.getKey(), -n);
            total += n;
        }
        root(server).put("manifest", new CompoundTag());
        long got = Treasury.createForGovernment(server, value);
        if (total > 0) Warehouse.log(server, "[shipping] " + total + " undelivered item(s) shipped automatically; government earned " + got);
        return total;
    }

    private static int setManifest(MinecraftServer server) {
        Warehouse.refresh(server);
        CompoundTag m = new CompoundTag();
        double share = Config.SHIP_DAILY_SHARE.get();
        for (Map.Entry<String, Long> e : Warehouse.allStock().entrySet()) {
            long n = (long) Math.floor(e.getValue() * share);
            if (n > 0) m.putLong(e.getKey(), n);
        }
        root(server).put("manifest", m);
        PPData.get(server).setDirty();
        return m.size();
    }

    // ---- Docks ----

    /** The government registers a container at a trade port as one player's dock. */
    public static String addDock(MinecraftServer server, UUID owner, String ownerName, ServerLevel level, BlockPos pos, String by) {
        String port = portAt(server, level, pos);
        if (port == null) return "That block isn't at a working trade port.";
        String key = Warehouse.key(level, pos);
        if (Warehouse.handler(server, key) == null) return "That block isn't a container.";
        CompoundTag t = new CompoundTag();
        t.putUUID("owner", owner);
        t.putString("name", ownerName);
        t.putString("port", port);
        sub(server, "docks").put(key, t);
        PPData.get(server).setDirty();
        Warehouse.log(server, "[shipping] " + by + " gave " + ownerName + " a dock at " + port + " (" + pos.toShortString() + ")");
        return ownerName + " now has a dock at " + port + ". Goods on today's shipment unloaded there ship to " + Config.MAINLAND_NAME.get() + ".";
    }

    public static String removeDock(MinecraftServer server, ServerLevel level, BlockPos pos, String by) {
        CompoundTag docks = sub(server, "docks");
        String key = Warehouse.key(level, pos);
        if (!docks.contains(key)) return "There's no dock there.";
        String name = docks.getCompound(key).getString("name");
        docks.remove(key);
        PPData.get(server).setDirty();
        Warehouse.log(server, "[shipping] " + by + " removed " + name + "'s dock at " + pos.toShortString());
        return "Removed " + name + "'s dock.";
    }

    public static String listDocks(MinecraftServer server) {
        CompoundTag docks = sub(server, "docks");
        if (docks.isEmpty()) return "No docks yet. The President or the Infrastructure Minister registers one with /gov dock add <player> <x> <y> <z>.";
        StringBuilder b = new StringBuilder("Docks:");
        for (String k : docks.getAllKeys()) {
            CompoundTag t = docks.getCompound(k);
            b.append("\n  ").append(t.getString("name")).append(" at ").append(t.getString("port")).append(" (").append(Warehouse.pos(k).toShortString()).append(")");
        }
        return b.toString();
    }

    /** Once a minute: ships goods on today's shipment that were unloaded into a dock. */
    public static void processDocks(MinecraftServer server) {
        CompoundTag docks = sub(server, "docks");
        if (docks.isEmpty()) return;
        CompoundTag manifest = sub(server, "manifest");
        if (manifest.isEmpty()) return;
        double mainland = EconomyDaily.mainlandRate(server);
        CompoundTag ports = sub(server, "ports");
        for (String key : new ArrayList<>(docks.getAllKeys())) {
            CompoundTag dock = docks.getCompound(key);
            String port = dock.getString("port");
            if (!ports.contains(port)) continue;
            long retire = ports.getCompound(port).getLong("retireAt");
            if (retire != 0 && retire <= System.currentTimeMillis()) continue;
            IItemHandler h = Warehouse.handler(server, key);
            if (h == null) continue; // unloaded chunk or broken container
            double rate = payRate(Warehouse.pos(ports.getCompound(port).getString("pos")));
            long value = 0, items = 0;
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack st = h.getStackInSlot(i);
                if (st.isEmpty() || !Warehouse.tradable(st)) continue;
                String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
                long want = manifest.getLong(id);
                if (want <= 0) continue;
                String name = st.getHoverName().getString();
                int n = h.extractItem(i, (int) Math.min(want, st.getCount()), false).getCount();
                if (n <= 0) continue;
                manifest.putLong(id, want - n);
                value += (long) Math.floor(Warehouse.sellQuote(id, n) * mainland);
                items += n;
                Warehouse.stockMoved(server, id, -n); // goods taken from the market vaults for shipping aren't theft
                lines.add(n + " " + name);
            }
            if (items == 0) continue;
            long commission = ShipMath.pay(value, rate);
            UUID owner = dock.getUUID("owner");
            Treasury.create(server, Treasury.HAULING, owner, commission);
            long gov = Treasury.createForGovernment(server, value - commission);
            PPData.get(server).setDirty();
            Warehouse.log(server, "[shipping] " + dock.getString("name") + "'s dock at " + port + " shipped " + items + " item(s) worth " + value
                    + "; commission " + commission + ", government " + gov);
            ServerPlayer p = server.getPlayerList().getPlayer(owner);
            if (p != null) p.sendSystemMessage(dev.neoplex.core.Theme.msg("Your dock at " + port + " shipped " + String.join(", ", lines) + " to "
                    + Config.MAINLAND_NAME.get() + ". Your commission (" + pct(rate) + "): " + Economies.fmt(commission)
                    + ". The government earned " + Economies.fmt(gov) + "."));
        }
    }

    public static String status(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        StringBuilder b = new StringBuilder();
        Map<String, Long> m = manifest(server);
        b.append("Today's shipment to ").append(Config.MAINLAND_NAME.get()).append(": ").append(m.isEmpty() ? "nothing left" : "");
        int shown = 0;
        for (Map.Entry<String, Long> e : m.entrySet()) {
            if (shown++ >= 10) { b.append(" ..."); break; }
            b.append(shown > 1 ? ", " : "").append(e.getValue()).append(" ").append(e.getKey());
        }
        CompoundTag docks = sub(server, "docks");
        for (String k : docks.getAllKeys()) {
            CompoundTag t = docks.getCompound(k);
            if (t.getUUID("owner").equals(p.getUUID())) b.append("\nYour dock: ").append(t.getString("port")).append(" (").append(Warehouse.pos(k).toShortString()).append(")");
        }
        return b.toString();
    }

    private Shipping() {}
}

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

    static CompoundTag sub(MinecraftServer server, String key) {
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
        dev.neoplex.core.Notify.noticeAll(server, "port:" + name, "Trade port " + name + " closes in " + days + " days. Use the new port.");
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

    /** A trade port: {@code retireAt} is when it closes for good, 0 for never. */
    public record Port(String name, String key, double pay, long retireAt) {
        public boolean closed() { return retireAt != 0 && retireAt <= System.currentTimeMillis(); }
    }

    public static List<Port> ports(MinecraftServer server) {
        CompoundTag ports = sub(server, "ports");
        List<Port> out = new ArrayList<>();
        for (String n : new java.util.TreeSet<>(ports.getAllKeys())) {
            CompoundTag p = ports.getCompound(n);
            out.add(new Port(n, p.getString("pos"), payRate(Warehouse.pos(p.getString("pos"))), p.getLong("retireAt")));
        }
        return out;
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

    /** How much of today's shipment of this item hasn't reached a dock yet. */
    public static long remaining(MinecraftServer server, String id) {
        return Math.max(0, sub(server, "manifest").getLong(id));
    }

    /** The government's share of shipping receipts not cashed yet: counted as its money for the Mainland rate and savings limit. */
    public static long pendingGovernment(MinecraftServer server) {
        CompoundTag all = sub(server, "receipts");
        long n = 0;
        for (String k : all.getAllKeys()) {
            CompoundTag r = all.getCompound(k);
            if (!r.getBoolean("paid")) n += Math.max(0, r.getLong("value") - r.getLong("commission"));
        }
        return n;
    }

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

    /**
     * What the Mainland pays for n of an item taken from a market holding {@code stock} of it (cargo on its way counts
     * as stock, so loading a train doesn't raise the price): a share of the current market price, falling step by step
     * like a sale. The Mainland is where extra stock goes, so it pays less than the market (user 2026-12-23).
     */
    public static long mainlandValue(String id, long n, long stock) {
        double v = dev.neoplex.core.rules.StockMath.sellValue(Warehouse.targetPrice(id), Warehouse.target(id),
                Config.EMPTY_PRICE_MULTIPLIER.get(), Math.max(0, stock - n), n);
        return (long) Math.floor(dev.neoplex.core.rules.StockMath.payout(v) * Config.MAINLAND_PRICE_SHARE.get());
    }

    /** Ships what wasn't delivered, from the market at half price, all to the government. Returns items removed. */

    private static long autoShip(MinecraftServer server) {
        long total = 0, value = 0;
        for (Map.Entry<String, Long> e : manifest(server).entrySet()) {
            Warehouse.refresh(server);
            long before = Warehouse.stock(e.getKey());
            // Goods already taken out of the vaults for the shipment (still on their way to a dock) aren't taken twice:
            // they leave the market's books now, and the rest ships from the vaults.
            long booked = PPData.get(server).expectedStock.getOrDefault(e.getKey(), 0L);
            long missing = Math.max(0, booked - before);
            long inTransit = Math.min(missing, e.getValue());
            if (inTransit > 0) Warehouse.stockMoved(server, e.getKey(), -inTransit);
            long n = 0;
            if (e.getValue() - inTransit > 0) for (ItemStack s : Warehouse.extract(server, e.getKey(), e.getValue() - inTransit)) n += s.getCount();
            if (n <= 0) continue;
            // Valued at the stock the goods were taken from; the Mainland's own traders pay half.
            value += (long) Math.floor(mainlandValue(e.getKey(), n, Math.max(before, booked)) * Config.AUTO_SHIP_SHARE.get());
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

    public static CompoundTag docks(MinecraftServer server) { return sub(server, "docks"); }

    public static String removeDock(MinecraftServer server, ServerLevel level, BlockPos pos, String by) { return removeDock(server, Warehouse.key(level, pos), by); }

    /** The same by its key, for a dock that's far away. */
    public static String removeDock(MinecraftServer server, String key, String by) {
        CompoundTag docks = sub(server, "docks");
        if (!docks.contains(key)) return "There's no dock there.";
        String name = docks.getCompound(key).getString("name");
        docks.remove(key);
        PPData.get(server).setDirty();
        Warehouse.log(server, "[shipping] " + by + " removed " + name + "'s dock at " + Warehouse.pos(key).toShortString());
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

    /** Once a minute: ships goods on today's shipment and active Industrial Contracts unloaded into a dock. */
    public static void processDocks(MinecraftServer server) {
        CompoundTag docks = sub(server, "docks");
        if (docks.isEmpty()) return;
        CompoundTag manifest = sub(server, "manifest");
        boolean hasContracts = Contracts.hasRemaining(server);
        if (manifest.isEmpty() && !hasContracts) return;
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
                if (st.isEmpty()) continue;
                // Unpack Create Cardboard Packages when shippingAcceptPackages is enabled
                if (Config.SHIPPING_ACCEPT_PACKAGES.get() && dev.neoplex.core.compat.CreateMarketBridge.isPackage(st)) {
                    IItemHandler inner = dev.neoplex.core.compat.CreateMarketBridge.packageContents(st);
                    if (inner != null) {
                        // Plan changes against the snapshot first so a failed write-back can NEVER duplicate payouts/receipts.
                        record Take(int slot, String rawId, String poolId, String name, int count, boolean contract) {}
                        List<Take> planned = new ArrayList<>();
                        java.util.Map<String, Long> wantLeft = new java.util.HashMap<>();
                        boolean anyLeft = false;
                        // Track remaining contract quantities locally while planning
                        java.util.Map<String, Long> contractLeft = new java.util.HashMap<>();
                        if (hasContracts) {
                            for (Contracts.Order o : Contracts.active(server)) {
                                if (o.remaining() > 0) contractLeft.merge(o.itemId(), o.remaining(), Long::sum);
                            }
                        }
                        for (int j = 0; j < inner.getSlots(); j++) {
                            ItemStack in = inner.getStackInSlot(j);
                            if (in.isEmpty()) continue;
                            String inId = BuiltInRegistries.ITEM.getKey(in.getItem()).toString();
                            int avail = in.getCount();
                            if (hasContracts) {
                                long cRem = contractLeft.getOrDefault(inId, 0L);
                                if (cRem > 0) {
                                    int take = (int) Math.min(cRem, avail);
                                    planned.add(new Take(j, inId, "", in.getHoverName().getString(), take, true));
                                    contractLeft.put(inId, cRem - take);
                                    avail -= take;
                                }
                            }
                            if (avail > 0 && Warehouse.tradable(in)) {
                                String poolId = Warehouse.pool(inId);
                                long mRem = wantLeft.computeIfAbsent(poolId, manifest::getLong);
                                if (mRem > 0) {
                                    int take = (int) Math.min(mRem, avail);
                                    planned.add(new Take(j, inId, poolId, in.getHoverName().getString(), take, false));
                                    wantLeft.put(poolId, mRem - take);
                                    avail -= take;
                                }
                            }
                            if (avail > 0) anyLeft = true;
                        }
                        if (!planned.isEmpty()) {
                            boolean updated = false;
                            if (!anyLeft) {
                                // Package is completely emptied by this shipment: remove exactly 1 package.
                                updated = !h.extractItem(i, 1, false).isEmpty();
                            } else if (st.getCount() == 1 && h instanceof net.neoforged.neoforge.items.IItemHandlerModifiable modH) {
                                // Apply extractions to a copy and write the updated contents back into the package component.
                                ItemStack copy = st.copy();
                                for (Take t : planned) inner.extractItem(t.slot, t.count, false);
                                if (dev.neoplex.core.compat.CreateMarketBridge.setPackageContents(copy, inner)) {
                                    modH.setStackInSlot(i, copy);
                                    updated = true;
                                }
                            }
                            if (updated) {
                                for (Take t : planned) {
                                    if (t.contract) {
                                        long[] hit = Contracts.consume(server, t.rawId, t.count);
                                        if (hit[0] > 0) {
                                            value += hit[1];
                                            items += hit[0];
                                            lines.add(hit[0] + " " + t.name + " (Contract)");
                                        }
                                    } else {
                                        long want = manifest.getLong(t.poolId);
                                        int n = (int) Math.min(want, t.count);
                                        if (n > 0) {
                                            manifest.putLong(t.poolId, want - n);
                                            value += mainlandValue(t.poolId, n, Math.max(Warehouse.stock(t.poolId), PPData.get(server).expectedStock.getOrDefault(t.poolId, 0L)));
                                            items += n;
                                            Warehouse.stockMoved(server, t.poolId, -n);
                                            lines.add(n + " " + t.name);
                                        }
                                    }
                                }
                            }
                        }
                    }
                    continue;
                }
                String rawId = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
                // Loose Industrial Contract items (crafted Create goods)
                if (hasContracts) {
                    int canTake = 0;
                    for (Contracts.Order o : Contracts.active(server)) {
                        if (o.itemId().equals(rawId) && o.remaining() > 0) {
                            canTake += (int) Math.min(o.remaining(), st.getCount() - canTake);
                            if (canTake >= st.getCount()) break;
                        }
                    }
                    if (canTake > 0) {
                        int extracted = h.extractItem(i, canTake, false).getCount();
                        if (extracted > 0) {
                            long[] contractHit = Contracts.consume(server, rawId, extracted);
                            if (contractHit[0] > 0) {
                                value += contractHit[1];
                                items += contractHit[0];
                                lines.add(contractHit[0] + " " + st.getHoverName().getString() + " (Contract)");
                            }
                            // If another dock or race reduced remaining below extracted, return the unconsumed remainder safely.
                            int leftover = extracted - (int) contractHit[0];
                            if (leftover > 0) {
                                net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(h, st.copyWithCount(leftover), false);
                            }
                            st = h.getStackInSlot(i);
                            if (st.isEmpty()) continue;
                        }
                    }
                }
                if (manifest.isEmpty() || !Warehouse.tradable(st)) continue;
                String id = Warehouse.pool(rawId);
                long want = manifest.getLong(id);
                if (want <= 0) continue;
                String name = st.getHoverName().getString();
                int n = h.extractItem(i, (int) Math.min(want, st.getCount()), false).getCount();
                if (n <= 0) continue;
                manifest.putLong(id, want - n);
                value += mainlandValue(id, n, Math.max(Warehouse.stock(id), PPData.get(server).expectedStock.getOrDefault(id, 0L)));
                items += n;
                Warehouse.stockMoved(server, id, -n); // goods taken from the market vaults for shipping aren't theft
                lines.add(n + " " + name);
            }
            if (items == 0) continue;
            // No money yet: the Mainland pays with a receipt, cashed at the government bank (user 2026-12-23).
            long commission = ShipMath.pay(value, rate);
            ItemStack receipt = newReceipt(server, value, commission, port);
            ItemStack left = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(h, receipt, false);
            if (!left.isEmpty()) { // dock full: drop the receipt on top of it
                ServerLevel lvl = Warehouse.level(server, key);
                BlockPos at = Warehouse.pos(key);
                if (lvl != null) net.minecraft.world.Containers.dropItemStack(lvl, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, left);
            }
            PPData.get(server).setDirty();
            Warehouse.log(server, "[shipping] " + dock.getString("name") + "'s dock at " + port + " shipped " + items + " item(s) worth " + value
                    + "; receipt " + receiptId(receipt) + " (commission " + commission + ")");
            UUID owner = dock.getUUID("owner");
            ServerPlayer p = server.getPlayerList().getPlayer(owner);
            dev.neoplex.core.Notify.notice(server, owner, "dock:" + port + ":" + dock.getString("name"), "Your dock at " + port + " shipped " + String.join(", ", lines) + " to "
                    + Config.MAINLAND_NAME.get() + ". A shipping receipt worth " + Economies.fmt(value) + " is in the dock. Cash it at the government bank: "
                    + "whoever hands it in gets the commission (" + pct(rate) + ", " + Economies.fmt(commission) + ").",
                    "Dock shipped goods: " + Economies.fmt(value) + " receipt");
        }
    }

    // ---- Shipping receipts ----

    private static final String RECEIPT_KEY = "neoplexReceipt";

    private static ItemStack newReceipt(MinecraftServer server, long value, long commission, String port) {
        CompoundTag all = sub(server, "receipts");
        long id = root(server).getLong("nextReceipt") + 1;
        root(server).putLong("nextReceipt", id);
        CompoundTag t = new CompoundTag();
        t.putLong("value", value);
        t.putLong("commission", commission);
        t.putString("port", port);
        t.putLong("day", PriceHistory.dayNow());
        all.put(Long.toString(id), t);
        ItemStack st = new ItemStack(net.minecraft.world.item.Items.PAPER);
        CompoundTag data = new CompoundTag();
        data.putLong(RECEIPT_KEY, id);
        data.putString("neoplexReceiptToken", root(server).getString("token").isEmpty() ? token(server) : root(server).getString("token"));
        st.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(data));
        st.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Shipping receipt #" + id + ": " + Economies.fmt(value))
                .withStyle(s -> s.withItalic(false).withColor(dev.neoplex.core.Theme.ORANGE_RGB)));
        st.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(
                net.minecraft.network.chat.Component.literal("Paid by " + Config.MAINLAND_NAME.get() + " for goods shipped at " + port).withStyle(net.minecraft.ChatFormatting.GRAY),
                net.minecraft.network.chat.Component.literal("Cash it at a government bank. Whoever hands it in").withStyle(net.minecraft.ChatFormatting.GRAY),
                net.minecraft.network.chat.Component.literal("gets the commission: " + Economies.fmt(commission)).withStyle(net.minecraft.ChatFormatting.GRAY))));
        return st;
    }

    /** A random token per world, so a receipt made with commands in another world doesn't cash here. */
    private static String token(MinecraftServer server) {
        String t = UUID.randomUUID().toString();
        root(server).putString("token", t);
        PPData.get(server).setDirty();
        return t;
    }

    public static long receiptId(ItemStack st) {
        var cd = st.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (cd == null || !st.is(net.minecraft.world.item.Items.PAPER)) return 0;
        CompoundTag t = cd.copyTag();
        return t.contains(RECEIPT_KEY) ? t.getLong(RECEIPT_KEY) : 0;
    }

    /** Cashes the receipt in the player's main hand at a government bank. Returns a message, or null if it isn't a receipt. */
    public static String cash(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        ItemStack st = p.getMainHandItem();
        long id = receiptId(st);
        if (id == 0) return null;
        CompoundTag tag = st.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
        CompoundTag all = sub(server, "receipts");
        CompoundTag r = all.getCompound(Long.toString(id));
        if (r.isEmpty() || !tag.getString("neoplexReceiptToken").equals(root(server).getString("token"))) return "This receipt isn't one the Mainland issued. It's worthless.";
        if (r.getBoolean("paid")) { st.shrink(1); return "Receipt #" + id + " was already cashed. It's worthless."; }
        long value = r.getLong("value"), commission = Math.min(value, r.getLong("commission"));
        r.putBoolean("paid", true);
        r.putString("by", p.getGameProfile().getName());
        st.shrink(1);
        Treasury.create(server, Treasury.HAULING, p.getUUID(), commission);
        long gov = Treasury.createForGovernment(server, value - commission);
        PPData.get(server).setDirty();
        Warehouse.log(server, "[shipping] " + p.getGameProfile().getName() + " cashed receipt #" + id + ": commission " + commission + ", government " + gov);
        return "Cashed receipt #" + id + ". Your commission: " + Economies.fmt(commission) + " (into your bank). The government earned " + Economies.fmt(gov)
                + (gov < value - commission ? " (its savings are full, so the rest wasn't paid)." : ".");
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
        List<Contracts.Order> contracts = Contracts.active(server);
        if (!contracts.isEmpty()) {
            b.append("\nIndustrial Contracts: ").append(Contracts.summary(server));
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

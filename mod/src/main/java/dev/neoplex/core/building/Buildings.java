package dev.neoplex.core.building;

import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.market.MarketList;
import dev.neoplex.core.market.Shipping;
import dev.neoplex.core.market.Warehouse;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.capabilities.Capabilities;
import xaero.pac.common.server.player.config.PlayerConfig;

import java.util.*;

/**
 * Government buildings: an official marks the connected government chunks they stand in as a Market, Farmer's Market,
 * Bank, Warehouse or Dock. Storage is marked by two corners (StorageMarker); the building keeps a checklist, alerts, a manager and an
 * activity log. Saved in PPData.extra "buildings". A Market, Farmer's Market or Bank uses the counter of the same id.
 */
public final class Buildings {
    public static final String[] KINDS = {"market", "farm", "bank", "warehouse", "dock"};
    static final int MAX_CHUNKS = 64, MAX_BOX_SIDE = 128, MAX_BOX_BLOCKS = 131_072, LOG_SIZE = 40;

    public static String pretty(String kind) {
        return switch (kind) { case "market" -> "Market"; case "farm" -> "Farmer's Market"; case "bank" -> "Bank"; case "warehouse" -> "Warehouse"; case "dock" -> "Dock"; default -> kind; };
    }

    /** The power an official needs to set up and run this kind of building. */
    public static Role.Perm perm(String kind) {
        return switch (kind) { case "bank" -> Role.Perm.BANK; case "dock" -> Role.Perm.LAND_WARRANTS; default -> Role.Perm.WAREHOUSE; };
    }

    static CompoundTag all(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (!d.extra.contains("buildings")) d.extra.put("buildings", new CompoundTag());
        return d.extra.getCompound("buildings");
    }

    public static List<String> ids(MinecraftServer server) { return new ArrayList<>(all(server).getAllKeys()); }

    public static CompoundTag get(MinecraftServer server, String id) {
        CompoundTag all = all(server);
        return all.contains(id) ? all.getCompound(id) : null;
    }

    static void dirty(MinecraftServer server) { PPData.get(server).setDirty(); }

    public static String name(CompoundTag b) { return b.getString("name"); }
    public static String kind(CompoundTag b) { return b.getString("kind"); }

    public static UUID manager(CompoundTag b) { return b.hasUUID("manager") ? b.getUUID("manager") : null; }

    /** A fired employee stops managing every building. */
    public static void dropManager(MinecraftServer server, UUID who) {
        CompoundTag all = all(server);
        for (String id : all.getAllKeys()) {
            CompoundTag b = all.getCompound(id);
            if (who.equals(manager(b))) { b.remove("manager"); log(server, id, "The manager was let go"); dirty(server); }
        }
    }

    public static Set<Long> chunks(CompoundTag b) {
        Set<Long> s = new HashSet<>();
        for (long l : b.getLongArray("chunks")) s.add(l);
        return s;
    }

    /** Normalized 3D plot box {x0, y0, z0, x1, y1, z1}, or null for legacy chunk-based buildings. */
    public static int[] box(CompoundTag b) {
        if (!b.contains("box")) return null;
        int[] raw = b.getIntArray("box");
        return raw.length == 6 ? normalizeBox(raw[0], raw[1], raw[2], raw[3], raw[4], raw[5]) : null;
    }

    public static boolean hasBox(CompoundTag b) { return box(b) != null; }

    public static int[] normalizeBox(int x0, int y0, int z0, int x1, int y1, int z1) {
        return BuildingBox.normalize(x0, y0, z0, x1, y1, z1);
    }

    public static boolean boxContains(int[] box, int x, int y, int z) {
        return BuildingBox.contains(box, x, y, z);
    }

    public static boolean boxesOverlap(int[] a, int[] b) {
        return BuildingBox.overlaps(a, b);
    }

    public static boolean boxOverlapsChunk(int[] box, int cx, int cz) {
        return BuildingBox.overlapsChunk(box, cx, cz);
    }

    public static long boxVolume(int[] box) {
        return BuildingBox.volume(box);
    }

    public static String boxSize(int[] box) {
        return BuildingBox.size(box);
    }

    /** Inclusive chunk bounds {cx0, cz0, cx1, cz1} touched by a box. */
    public static int[] boxChunksBounds(int[] box) {
        return BuildingBox.chunksBounds(box);
    }

    /** The building whose plot holds this block, or null. Corner-based boxes are checked before legacy chunk plots. */
    public static String at(MinecraftServer server, ServerLevel level, BlockPos pos) {
        String dim = level.dimension().location().toString();
        CompoundTag all = all(server);
        for (String id : all.getAllKeys()) {
            CompoundTag b = all.getCompound(id);
            if (!b.getString("dim").equals(dim)) continue;
            int[] bx = box(b);
            if (bx != null && boxContains(bx, pos.getX(), pos.getY(), pos.getZ())) return id;
        }
        long c = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        for (String id : all.getAllKeys()) {
            CompoundTag b = all.getCompound(id);
            if (b.getString("dim").equals(dim) && !hasBox(b) && chunks(b).contains(c)) return id;
        }
        return null;
    }

    /** Whether any government building plot (3D box or legacy chunk) touches this chunk. */
    public static boolean overlapsChunk(MinecraftServer server, String dim, int cx, int cz) {
        long c = ChunkPos.asLong(cx, cz);
        CompoundTag all = all(server);
        for (String id : all.getAllKeys()) {
            CompoundTag b = all.getCompound(id);
            if (!b.getString("dim").equals(dim)) continue;
            int[] bx = box(b);
            if (bx != null) { if (boxOverlapsChunk(bx, cx, cz)) return true; }
            else if (chunks(b).contains(c)) return true;
        }
        return false;
    }

    static boolean inPlot(CompoundTag b, String storageKey) {
        if (storageKey == null || storageKey.isEmpty()) return false;
        String[] p = storageKey.split("\\|");
        if (p.length < 4 || !p[0].equals(b.getString("dim"))) return false;
        int x = Integer.parseInt(p[1]), y = Integer.parseInt(p[2]), z = Integer.parseInt(p[3]);
        int[] bx = box(b);
        if (bx != null) return boxContains(bx, x, y, z);
        return chunks(b).contains(ChunkPos.asLong(x >> 4, z >> 4));
    }

    /** Officials with this building's power, or its manager. */
    public static boolean canRun(MinecraftServer server, UUID who, String id) {
        CompoundTag b = get(server, id);
        if (b == null) return false;
        // A manager only while they're still employed: firing someone ends their control too
        return Government.can(server, who, perm(kind(b))) || (who.equals(manager(b)) && PPData.get(server).employees.containsKey(who));
    }

    public static void log(MinecraftServer server, String id, String line) {
        CompoundTag b = get(server, id);
        if (b == null) return;
        ListTag log = b.getList("log", Tag.TAG_STRING);
        log.add(0, StringTag.valueOf(System.currentTimeMillis() + "|" + line));
        while (log.size() > LOG_SIZE) log.remove(log.size() - 1);
        b.put("log", log);
        dirty(server);
        Warehouse.log(server, "[building " + id + "] " + line);
    }

    /** Called from market sales and purchases: logs on the building that owns this counter, if any. */
    public static void counterLog(MinecraftServer server, PPData.Counter counter, String line) {
        for (var e : PPData.get(server).counters.entrySet())
            if (e.getValue() == counter && get(server, e.getKey()) != null) { log(server, e.getKey(), line); return; }
    }

    public static List<String[]> logLines(CompoundTag b) {
        List<String[]> out = new ArrayList<>();
        for (Tag t : b.getList("log", Tag.TAG_STRING)) {
            String s = t.getAsString();
            int i = s.indexOf('|');
            if (i > 0) out.add(new String[] {s.substring(0, i), s.substring(i + 1)});
        }
        return out;
    }

    // ---- Actions (each returns the message for the player) ----

    public static String create(ServerPlayer p, String kind) {
        MinecraftServer server = p.getServer();
        if (!Arrays.asList(KINDS).contains(kind)) return "There's no building type called " + kind + ".";
        if (!Government.can(server, p.getUUID(), perm(kind))) return "Setting up a " + pretty(kind) + " needs the " + perm(kind).id + " power.";
        ServerLevel level = p.serverLevel();
        var claims = dev.neoplex.core.opac.Opac.api(server).getServerClaimsManager();
        var dim = level.dimension().location();
        ChunkPos start = p.chunkPosition();
        if (dev.neoplex.core.land.Plots.PICKED.getOrDefault(p.getUUID(), List.of()).isEmpty() && !isGov(claims, dim, start.x, start.z))
            return "Stand on government land, or pick government chunks on the Land map first.";
        // The chunks picked on the Land map, or else just the one you stand in
        Set<Long> taken = taken(server, dim.toString());
        Set<Long> plot = new LinkedHashSet<>();
        List<long[]> picked = dev.neoplex.core.land.Plots.PICKED.getOrDefault(p.getUUID(), List.of());
        if (picked.isEmpty()) plot.add(start.toLong());
        else for (long[] c : picked) plot.add(ChunkPos.asLong((int) c[0], (int) c[1]));
        String why = checkPlot(claims, dim, plot, taken, null);
        if (why != null) return why;
        dev.neoplex.core.land.Plots.PICKED.remove(p.getUUID());
        String base = kind, id = base;
        CompoundTag all = all(server);
        for (int n = 2; all.contains(id) || PPData.get(server).counters.containsKey(id); n++) id = base + n;
        CompoundTag b = new CompoundTag();
        b.putString("kind", kind);
        b.putString("name", pretty(kind) + (id.equals(base) ? "" : " " + id.substring(base.length())));
        b.putString("dim", dim.toString());
        b.putLongArray("chunks", new ArrayList<>(plot));
        b.putLong("created", System.currentTimeMillis());
        all.put(id, b);
        if (kind.equals("market") || kind.equals("farm") || kind.equals("bank")) {
            PPData.Counter c = PPData.get(server).counters.get(id);
            if (c == null) { c = new PPData.Counter("", null, null); c.kind = kind; PPData.get(server).counters.put(id, c); }
        }
        dirty(server);
        log(server, id, p.getGameProfile().getName() + " made this plot a " + pretty(kind));
        dev.neoplex.core.land.Plots.PICKED.remove(p.getUUID());
        return "This plot (" + plot.size() + (plot.size() == 1 ? " chunk" : " chunks") + ") is now a " + pretty(kind) + ". Next, mark its storage: open its page in the Neoplex menu (J) and press Mark Storage.";
    }

    /** Null if this 3D box can be a building plot (or resized plot): within bounds, on government land, and not overlapping another building. */
    static String checkBox(MinecraftServer server, ServerLevel level, int[] bx, String ignoreId) {
        if (bx[3] - bx[0] + 1 > MAX_BOX_SIDE || bx[4] - bx[1] + 1 > MAX_BOX_SIDE || bx[5] - bx[2] + 1 > MAX_BOX_SIDE)
            return "Each side of a building plot can be at most " + MAX_BOX_SIDE + " blocks.";
        if (boxVolume(bx) > MAX_BOX_BLOCKS)
            return "A building plot can be at most " + MAX_BOX_BLOCKS + " blocks total.";
        var claims = dev.neoplex.core.opac.Opac.api(server).getServerClaimsManager();
        var dim = level.dimension().location();
        int[] cb = boxChunksBounds(bx);
        for (int cx = cb[0]; cx <= cb[2]; cx++)
            for (int cz = cb[1]; cz <= cb[3]; cz++)
                if (!isGov(claims, dim, cx, cz)) return "Every part of the building plot has to be on government land.";
        String dimStr = dim.toString();
        CompoundTag all = all(server);
        for (String otherId : all.getAllKeys()) {
            if (otherId.equals(ignoreId)) continue;
            CompoundTag other = all.getCompound(otherId);
            if (!other.getString("dim").equals(dimStr)) continue;
            int[] ob = box(other);
            if (ob != null) {
                if (boxesOverlap(bx, ob)) return "That plot overlaps " + name(other) + ".";
            } else {
                for (long ck : chunks(other))
                    if (boxOverlapsChunk(bx, ChunkPos.getX(ck), ChunkPos.getZ(ck))) return "That plot overlaps " + name(other) + ".";
            }
        }
        return null;
    }

    /** Creates a corner-based 3D government building plot. */
    public static String createBox(ServerPlayer p, String kind, BlockPos a, BlockPos c) {
        MinecraftServer server = p.getServer();
        if (!Arrays.asList(KINDS).contains(kind)) return "There's no building type called " + kind + ".";
        if (!Government.can(server, p.getUUID(), perm(kind))) return "Setting up a " + pretty(kind) + " needs the " + perm(kind).id + " power.";
        int[] bx = normalizeBox(a.getX(), a.getY(), a.getZ(), c.getX(), c.getY(), c.getZ());
        String why = checkBox(server, p.serverLevel(), bx, null);
        if (why != null) return why;
        String base = kind, id = base;
        CompoundTag all = all(server);
        for (int n = 2; all.contains(id) || PPData.get(server).counters.containsKey(id); n++) id = base + n;
        CompoundTag b = new CompoundTag();
        b.putString("kind", kind);
        b.putString("name", pretty(kind) + (id.equals(base) ? "" : " " + id.substring(base.length())));
        b.putString("dim", p.serverLevel().dimension().location().toString());
        b.putIntArray("box", bx);
        b.putLong("created", System.currentTimeMillis());
        all.put(id, b);
        if (kind.equals("market") || kind.equals("farm") || kind.equals("bank")) {
            PPData.Counter ct = PPData.get(server).counters.get(id);
            if (ct == null) { ct = new PPData.Counter("", null, null); ct.kind = kind; PPData.get(server).counters.put(id, ct); }
        }
        dirty(server);
        log(server, id, p.getGameProfile().getName() + " made a " + boxSize(bx) + " " + pretty(kind) + " plot");
        StorageMarker.showPlot(p, id);
        return "Created " + name(b) + " (" + boxSize(bx) + "). Next, mark its storage on its page in the Neoplex menu (J).";
    }

    /** Resizes an existing building to a corner-based 3D box (also converts a legacy chunk plot). */
    public static String resizeBox(ServerPlayer p, String id, BlockPos a, BlockPos c) {
        MinecraftServer server = p.getServer();
        CompoundTag b = get(server, id);
        if (b == null) return "No such building.";
        if (!Government.can(server, p.getUUID(), perm(kind(b)))) return "Changing a building's plot needs the " + perm(kind(b)).id + " power.";
        if (!b.getString("dim").equals(p.serverLevel().dimension().location().toString())) return "That building is in another dimension.";
        int[] bx = normalizeBox(a.getX(), a.getY(), a.getZ(), c.getX(), c.getY(), c.getZ());
        String why = checkBox(server, p.serverLevel(), bx, id);
        if (why != null) return why;
        for (String[] s : storage(server, id)) {
            BlockPos q = Warehouse.pos(s[1]);
            if (!BuildingBox.contains(bx, q.getX(), q.getY(), q.getZ()))
                return "Can't shrink past linked " + s[0] + " at " + q.toShortString() + ". Remove or move it first.";
        }
        ListTag areas = b.getList("areas", Tag.TAG_COMPOUND);
        for (int i = 0; i < areas.size(); i++) {
            CompoundTag area = areas.getCompound(i);
            BlockPos lo = BlockPos.of(area.getLong("lo")), hi = BlockPos.of(area.getLong("hi"));
            if (!BuildingBox.contains(bx, lo.getX(), lo.getY(), lo.getZ()) || !BuildingBox.contains(bx, hi.getX(), hi.getY(), hi.getZ()))
                return "Can't shrink past marked storage Area " + (i + 1) + ". Remove it first.";
        }
        PPData.Counter ct = PPData.get(server).counters.get(id);
        if (ct != null && ct.pos != null && !ct.pos.isEmpty()) {
            BlockPos lp = Warehouse.pos(ct.pos);
            if (!BuildingBox.contains(bx, lp.getX(), lp.getY(), lp.getZ()))
                return "Can't shrink past the counter lectern at " + lp.toShortString() + ". Move it first.";
        }
        b.putIntArray("box", bx);
        b.remove("chunks");
        dirty(server);
        log(server, id, p.getGameProfile().getName() + " resized the plot to " + boxSize(bx));
        return name(b) + " is now a " + boxSize(bx) + " plot.";
    }

    /** Chunks already part of a building in this dimension (includes chunks touched by box-based buildings). */
    static Set<Long> taken(MinecraftServer server, String dim) {
        Set<Long> taken = new HashSet<>();
        CompoundTag all = all(server);
        for (String id : all.getAllKeys()) {
            CompoundTag b = all.getCompound(id);
            if (!b.getString("dim").equals(dim)) continue;
            int[] bx = box(b);
            if (bx != null) {
                int[] cb = boxChunksBounds(bx);
                for (int cx = cb[0]; cx <= cb[2]; cx++)
                    for (int cz = cb[1]; cz <= cb[3]; cz++)
                        taken.add(ChunkPos.asLong(cx, cz));
            } else taken.addAll(chunks(b));
        }
        return taken;
    }

    /** Null if these chunks can be a building (or join one): government land, free, joined together, and joined to {@code joinTo} if given. */
    static String checkPlot(xaero.pac.common.server.claims.api.IServerClaimsManagerAPI claims, net.minecraft.resources.ResourceLocation dim, Set<Long> plot, Set<Long> taken, Set<Long> joinTo) {
        if (plot.size() > MAX_CHUNKS) return "A building can have up to " + MAX_CHUNKS + " chunks.";
        for (long k : plot) {
            if (!isGov(claims, dim, ChunkPos.getX(k), ChunkPos.getZ(k))) return "Every chunk has to be government land.";
            if (taken.contains(k)) return "One of those chunks is already part of a building.";
        }
        Set<Long> all = new HashSet<>(plot);
        if (joinTo != null) all.addAll(joinTo);
        long first = joinTo != null && !joinTo.isEmpty() ? joinTo.iterator().next() : plot.iterator().next();
        Set<Long> seen = new HashSet<>(List.of(first));
        Deque<Long> q = new ArrayDeque<>(List.of(first));
        while (!q.isEmpty()) {
            long k = q.poll();
            int x = ChunkPos.getX(k), z = ChunkPos.getZ(k);
            for (long n : new long[] {ChunkPos.asLong(x + 1, z), ChunkPos.asLong(x - 1, z), ChunkPos.asLong(x, z + 1), ChunkPos.asLong(x, z - 1)})
                if (all.contains(n) && seen.add(n)) q.add(n);
        }
        if (seen.size() < all.size()) return joinTo == null ? "The chunks have to be joined together." : "The chunks have to touch the building.";
        return null;
    }

    /** Adds the chunks picked on the Land map to a building. */
    public static String extend(ServerPlayer p, String id) {
        MinecraftServer server = p.getServer();
        CompoundTag b = get(server, id);
        if (b == null) return "No such building.";
        if (!Government.can(server, p.getUUID(), perm(kind(b)))) return "Changing a building's land needs the " + perm(kind(b)).id + " power.";
        if (hasBox(b)) return "This building uses corner bounds. Use Resize Plot on its Settings page instead.";
        List<long[]> picked = dev.neoplex.core.land.Plots.PICKED.getOrDefault(p.getUUID(), List.of());
        if (picked.isEmpty()) return "Pick the chunks to add on the Land map first.";
        if (!b.getString("dim").equals(p.serverLevel().dimension().location().toString())) return "That building is in another dimension.";
        Set<Long> plot = new LinkedHashSet<>();
        for (long[] c : picked) plot.add(ChunkPos.asLong((int) c[0], (int) c[1]));
        Set<Long> mine = new LinkedHashSet<>(chunks(b));
        plot.removeAll(mine);
        if (plot.isEmpty()) return "Those chunks are already part of " + name(b) + ".";
        if (mine.size() + plot.size() > MAX_CHUNKS) return "A building can have up to " + MAX_CHUNKS + " chunks.";
        var claims = dev.neoplex.core.opac.Opac.api(server).getServerClaimsManager();
        String why = checkPlot(claims, p.serverLevel().dimension().location(), plot, taken(server, b.getString("dim")), mine);
        if (why != null) return why;
        mine.addAll(plot);
        b.putLongArray("chunks", new ArrayList<>(mine));
        dev.neoplex.core.land.Plots.PICKED.remove(p.getUUID());
        dirty(server);
        dev.neoplex.core.land.Plots.PICKED.remove(p.getUUID());
        log(server, id, p.getGameProfile().getName() + " added " + plot.size() + (plot.size() == 1 ? " chunk" : " chunks"));
        return name(b) + " now has " + mine.size() + " chunks.";
    }

    static boolean isGov(xaero.pac.common.server.claims.api.IServerClaimsManagerAPI claims, net.minecraft.resources.ResourceLocation dim, int x, int z) {
        var c = claims.get(dim, x, z);
        return c != null && PlayerConfig.SERVER_CLAIM_UUID.equals(c.getPlayerId());
    }

    public static String rename(ServerPlayer p, String id, String name) {
        CompoundTag b = get(p.getServer(), id);
        if (b == null) return "No such building.";
        if (!canRun(p.getServer(), p.getUUID(), id)) return "Only its manager or an official can rename it.";
        name = name.strip();
        if (name.isEmpty() || name.length() > 32) return "Names are 1 to 32 characters.";
        String old = name(b);
        b.putString("name", name);
        dirty(p.getServer());
        log(p.getServer(), id, p.getGameProfile().getName() + " renamed " + old + " to " + name);
        return "Renamed to " + name + ".";
    }

    /** Real storage only: chests, barrels, shulker boxes and storage mods' chests, crates and vaults; never hoppers, pots or machines. */
    public static boolean isStorage(ServerLevel level, BlockPos pos) {
        if (level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null) return false;
        var be = level.getBlockEntity(pos);
        if (be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity || be instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity
                || be instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity) return true;
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
        return !path.contains("hopper") && (path.contains("chest") || path.contains("barrel") || path.contains("vault") || path.contains("crate"));
    }

    /** Whether storage placed here should link itself: always, except a bank whose vault is already chosen. */
    public static boolean autoLinks(MinecraftServer server, String id) {
        CompoundTag b = get(server, id);
        if (b == null) return false;
        if (!kind(b).equals("bank")) return true;
        PPData.Counter c = PPData.get(server).counters.get(id);
        return c == null || c.intake == null || c.intake.isEmpty();
    }

    /** Links the storage block at pos (inside the plot) to the building, in the role the building still needs. */
    public static String link(MinecraftServer server, String who, UUID whoId, String id, ServerLevel level, BlockPos pos) {
        CompoundTag b = get(server, id);
        if (b == null) return "No such building.";
        if (!id.equals(at(server, level, pos))) return "That block isn't inside " + name(b) + "'s plot.";
        if (!isStorage(level, pos)) return "That block isn't storage. Use a chest, barrel or vault.";
        String key = Warehouse.key(level, pos);
        PPData d = PPData.get(server);
        String what;
        switch (kind(b)) {
            case "market", "farm" -> {
                PPData.Counter c = d.counters.get(id);
                if (Warehouse.contains(c.intake, key) || Warehouse.contains(c.shelf, key) || d.vaults.contains(key)) return "That's already linked.";
                if (c.intake == null || c.intake.isEmpty()) { c.intake = key; what = "Stock Chest"; }
                else { d.vaults.add(key); what = "warehouse storage"; }
                Warehouse.forceLoad(server, key, true);
            }
            case "bank" -> {
                PPData.Counter c = d.counters.get(id);
                if (key.equals(c.intake)) return "That's already the vault.";
                // The vault holds the bank's coins: only an official with the bank power picks it, never a manager
                if (!Government.can(server, whoId, perm("bank"))) return "Only an official with the bank power can choose the vault.";
                if (c.intake != null && !c.intake.isEmpty()) Warehouse.forceLoad(server, c.intake, false);
                c.intake = key; what = "Vault";
                Warehouse.forceLoad(server, key, true);
            }
            case "warehouse" -> {
                if (d.vaults.contains(key)) return "That's already linked.";
                d.vaults.add(key); what = "warehouse storage";
                Warehouse.forceLoad(server, key, true);
            }
            case "dock" -> {
                UUID owner = manager(b) != null ? manager(b) : whoId;
                String ownerName = d.player(owner).lastName;
                String r = Shipping.addDock(server, owner, ownerName == null ? who : ownerName, level, pos, who);
                if (r.startsWith("That block")) return r;
                what = "dock for " + (ownerName == null ? who : ownerName);
            }
            default -> { return "Unknown building."; }
        }
        d.setDirty();
        Warehouse.refresh(server);
        log(server, id, who + " linked the " + what + " at " + pos.toShortString());
        return "Linked as " + name(b) + "'s " + what + ".";
    }

    public static String setManager(ServerPlayer p, String id, String playerName) {
        MinecraftServer server = p.getServer();
        CompoundTag b = get(server, id);
        if (b == null) return "No such building.";
        if (!Government.can(server, p.getUUID(), perm(kind(b)))) return "Choosing a manager needs the " + perm(kind(b)).id + " power.";
        PPData d = PPData.get(server);
        if (playerName.equalsIgnoreCase("none")) { b.remove("manager"); dirty(server); log(server, id, p.getGameProfile().getName() + " removed the manager"); return name(b) + " has no manager now."; }
        UUID who = null;
        for (UUID u : d.employees.keySet()) if (playerName.equalsIgnoreCase(d.player(u).lastName)) who = u;
        if (who == null) return playerName + " isn't a government employee. Hire them first.";
        b.putUUID("manager", who);
        dirty(server);
        log(server, id, p.getGameProfile().getName() + " made " + d.player(who).lastName + " the manager");
        return d.player(who).lastName + " now manages " + name(b) + ".";
    }

    public static String remove(ServerPlayer p, String id) {
        MinecraftServer server = p.getServer();
        CompoundTag b = get(server, id);
        if (b == null) return "No such building.";
        if (!Government.can(server, p.getUUID(), perm(kind(b)))) return "Removing it needs the " + perm(kind(b)).id + " power.";
        PPData d = PPData.get(server);
        PPData.Counter c = d.counters.get(id);
        if (c != null) { d.counters.remove(id); for (String k : Warehouse.split(c.intake)) Warehouse.forceLoad(server, k, false); for (String k : Warehouse.split(c.shelf)) Warehouse.forceLoad(server, k, false); }
        if (kind(b).equals("warehouse") || kind(b).equals("market") || kind(b).equals("farm"))
            d.vaults.removeIf(k -> { boolean in = inPlot(b, k); if (in) Warehouse.forceLoad(server, k, false); return in; });
        if (kind(b).equals("dock")) {
            CompoundTag docks = Shipping.docks(server);
            for (String k : new ArrayList<>(docks.getAllKeys())) if (inPlot(b, k)) docks.remove(k);
        }
        all(server).remove(id);
        d.setDirty();
        Warehouse.refresh(server);
        Warehouse.log(server, "[building " + id + "] " + p.getGameProfile().getName() + " removed " + name(b));
        return name(b) + " is no longer a building. Its storage is unlinked and nothing inside was touched.";
    }

    // ---- Status for the menu ----

    /** Checklist rows: {label, done?, value}. */
    public static List<Object[]> checklist(MinecraftServer server, String id) {
        CompoundTag b = get(server, id);
        List<Object[]> out = new ArrayList<>();
        if (b == null) return out;
        int[] bx = box(b);
        if (bx != null) out.add(new Object[] {"Plot Marked Out", true, boxSize(bx) + " plot"});
        else {
            int n = chunks(b).size();
            out.add(new Object[] {"Plot Marked Out", true, n + (n == 1 ? " chunk" : " chunks")});
        }
        PPData d = PPData.get(server);
        PPData.Counter c = d.counters.get(id);
        switch (kind(b)) {
            case "market", "farm" -> {
                out.add(new Object[] {"Counter Book on a Lectern", c != null && c.pos != null && !c.pos.isEmpty(), c != null && c.pos != null && !c.pos.isEmpty() ? "Done" : "Missing"});
                boolean stock = stock(c) != null;
                out.add(new Object[] {"Stock Chest", stock, stock ? "Done" : "Not Marked Yet"});
            }
            case "bank" -> {
                out.add(new Object[] {"Bank Book on a Lectern", c != null && c.pos != null && !c.pos.isEmpty(), c != null && c.pos != null && !c.pos.isEmpty() ? "Done" : "Missing"});
                out.add(new Object[] {"Coin Vault", c != null && c.intake != null && !c.intake.isEmpty(), c != null && c.intake != null && !c.intake.isEmpty() ? "Done" : "Not Marked Yet"});
            }
            case "warehouse" -> {
                long v = d.vaults.stream().filter(k -> inPlot(b, k)).count();
                out.add(new Object[] {"Storage Vaults", v > 0, v > 0 ? v + " linked" : "Not Marked Yet"});
            }
            case "dock" -> {
                long k = Shipping.docks(server).getAllKeys().stream().filter(x -> inPlot(b, x)).count();
                boolean port = false;
                ServerLevel lv = server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, net.minecraft.resources.ResourceLocation.parse(b.getString("dim"))));
                if (lv != null) {
                    if (bx != null) {
                        int[] cb = boxChunksBounds(bx);
                        for (int cx = cb[0]; cx <= cb[2] && !port; cx++)
                            for (int cz = cb[1]; cz <= cb[3] && !port; cz++)
                                if (Shipping.portAt(server, lv, new ChunkPos(cx, cz).getMiddleBlockPosition(bx[1])) != null) port = true;
                    } else {
                        for (long l : chunks(b)) {
                            ChunkPos cp = new ChunkPos(l);
                            if (Shipping.portAt(server, lv, cp.getMiddleBlockPosition(64)) != null) { port = true; break; }
                        }
                    }
                }
                out.add(new Object[] {"At a Trade Port", port, port ? "Yes" : "Ask an Admin for a Port Here"});
                out.add(new Object[] {"Dock Containers", k > 0, k > 0 ? k + " linked" : "Not Marked Yet"});
            }
            default -> {}
        }
        return out;
    }

    public static boolean ready(MinecraftServer server, String id) {
        for (Object[] r : checklist(server, id)) if (!(Boolean) r[1]) return false;
        return true;
    }

    /** Linked storage rows: {label, storage key}. */
    public static List<String[]> storage(MinecraftServer server, String id) {
        CompoundTag b = get(server, id);
        List<String[]> out = new ArrayList<>();
        if (b == null) return out;
        PPData d = PPData.get(server);
        PPData.Counter c = d.counters.get(id);
        if (c != null) for (String k : Warehouse.split(c.intake)) out.add(new String[] {kind(b).equals("bank") ? "Vault" : "Stock Chest", k});
        if (c != null) for (String k : Warehouse.split(c.shelf)) out.add(new String[] {"Stock Chest", k});
        for (String k : d.vaults) if (inPlot(b, k)) out.add(new String[] {"Storage", k});
        if (kind(b).equals("dock")) for (String k : Shipping.docks(server).getAllKeys()) if (inPlot(b, k)) out.add(new String[] {"Dock of " + Shipping.docks(server).getCompound(k).getString("name"), k});
        return out;
    }

    /** A shop's Stock: every chest marked for it, those marked intake or shelf before the two became one included. Null when there's none. */
    private static String stock(PPData.Counter c) {
        if (c == null) return null;
        Set<String> all = new java.util.LinkedHashSet<>(Warehouse.split(c.intake));
        all.addAll(Warehouse.split(c.shelf));
        return all.isEmpty() ? null : String.join(";", all);
    }

    /** What needs attention now. */
    private static final Map<String, Object[]> ALERTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Alerts, worked out at most every 10 seconds per building (they read every linked container). */
    public static List<String> alerts(MinecraftServer server, String id) {
        Object[] hit = ALERTS.get(id);
        long now = System.currentTimeMillis();
        if (hit != null && now - (Long) hit[0] < 10_000) { @SuppressWarnings("unchecked") List<String> l = (List<String>) hit[1]; return l; }
        List<String> fresh = alertsNow(server, id);
        ALERTS.put(id, new Object[] {now, fresh});
        return fresh;
    }

    static List<String> alertsNow(MinecraftServer server, String id) {
        CompoundTag b = get(server, id);
        List<String> out = new ArrayList<>();
        if (b == null) return out;
        for (Object[] step : checklist(server, id)) if (!(Boolean) step[1]) return out; // no alerts while it's still being set up
        PPData.Counter c = PPData.get(server).counters.get(id);
        if (c != null && (kind(b).equals("market") || kind(b).equals("farm"))) {
            var stock = Warehouse.handler(server, String.join(";", Warehouse.stockKeys(c)));
            if (stock != null && isEmpty(stock)) out.add("The Stock is empty");
            if (stock != null && isFull(stock)) out.add("The Stock is full, so players can't sell");
            var wrong = new TreeSet<>(Warehouse.misplaced(server, c).keySet());
            if (!wrong.isEmpty()) { // named without counts, so it only alerts again when something new turns up
                String first = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(wrong.first()))).getHoverName().getString();
                out.add(first + (wrong.size() > 1 ? " and " + (wrong.size() - 1) + " more belong" : " belongs") + " at the " + ("farm".equals(c.kind) ? "government" : "farmer's") + " market");
            }
        }
        if (kind(b).equals("warehouse") || kind(b).equals("market") || kind(b).equals("farm")) {
            long missing = Warehouse.audit(server, false).values().stream().filter(gap -> gap < 0).count(); // extra goods that staff put in aren't missing
            if (missing > 0) out.add(missing + (missing == 1 ? " item is" : " items are") + " missing from storage");
        }
        return out;
    }

    static boolean isEmpty(net.neoforged.neoforge.items.IItemHandler h) {
        for (int i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty()) return false;
        return true;
    }

    static boolean isFull(net.neoforged.neoforge.items.IItemHandler h) {
        for (int i = 0; i < h.getSlots(); i++) if (h.getStackInSlot(i).isEmpty()) return false;
        return true;
    }

    /** Something a market is running low on: what it is, how many it has and how many are normal. */
    public record Low(MarketList.Entry item, long stock, long normal) {}

    /** The markets a building keeps stock for: a shop its own, a warehouse both, the others none. */
    public static List<String> markets(String kind) {
        return switch (kind) { case "market" -> List.of(MarketList.GOV); case "farm" -> List.of(MarketList.FARM); case "warehouse" -> List.of(MarketList.GOV, MarketList.FARM); default -> List.of(); };
    }

    /** Everything a market ("gov" or "farm") buys that's below a quarter of its normal stock, what's missing the most units first. */
    public static List<Low> lowStock(MinecraftServer server, String market) {
        Warehouse.refreshIfOlder(server, 200);
        List<Low> out = new ArrayList<>();
        for (var e : MarketList.of(market)) {
            if (Warehouse.importGood(e.id()) || !Warehouse.bought(e.id())) continue; // nobody can restock these by selling
            double normal = Warehouse.target(e.id());
            long stock = Warehouse.stock(e.id());
            if (normal > 0 && stock < normal / 4) out.add(new Low(e, stock, Math.max(1, Math.round(normal))));
        }
        out.sort(Comparator.comparingLong(l -> l.stock() - l.normal()));
        return out;
    }

    // ---- Alerts to managers, once a minute ----

    public static void tick(MinecraftServer server) {
        CompoundTag all = all(server);
        for (String id : all.getAllKeys()) {
            CompoundTag b = all.getCompound(id);
            List<String> now = alerts(server, id);
            ListTag before = b.getList("alerted", Tag.TAG_STRING);
            Set<String> old = new HashSet<>();
            for (Tag t : before) old.add(t.getAsString());
            ListTag next = new ListTag();
            Set<String> nextSet = new HashSet<>();
            for (String a : now) {
                next.add(StringTag.valueOf(a));
                nextSet.add(a);
                if (!old.contains(a)) notify(server, id, b, a);
            }
            if (!old.equals(nextSet)) {
                b.put("alerted", next);
                dirty(server);
            }
        }
    }

    static void notify(MinecraftServer server, String id, CompoundTag b, String alert) {
        Set<UUID> to = new HashSet<>(Government.holdersWith(server, perm(kind(b))));
        if (manager(b) != null) to.add(manager(b));
        for (UUID u : to) {
            ServerPlayer sp = server.getPlayerList().getPlayer(u);
            dev.neoplex.core.Notify.notice(server, u, "building:" + id + ":" + alert, name(b) + ": " + alert + ".", null);
        }
        log(server, id, "Alert: " + alert);
    }

    public static void resetForNewWorld() { ALERTS.clear(); }

    private Buildings() {}
}

package dev.neoplex.core.building;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.market.Shipping;
import dev.neoplex.core.market.Warehouse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Marking a building's storage like Create's glue: pick a job on the building's page, then click two corners. Every
 * chest, barrel and vault in the box gets that job; a chest clicked twice is marked alone. Chests placed later inside a
 * marked area take its job; chests outside every area do nothing. Areas show as coloured outlines while you mark.
 */
public final class StorageMarker {
    /** Jobs, with the label players see and the outline colour. */
    public static final String[] JOBS = {"stock", "storage", "vault", "dock"};
    static final String[] LABELS = {"Stock", "Storage", "Coin Vault", "Dock"};
    static final int[] COLORS = {0x4FA3FF, 0x7ED67E, 0xFFD700, 0x40E0D0};
    static final long MARK_MS = 120_000, SHOW_MS = 30_000;
    static final int MAX_BLOCKS = 65_536, PLOT_COLOR = 0x5FA8E8;

    private record Pending(String id, String job, BlockPos first, long until) {}
    private record PlotMark(String kindOrId, boolean resize, BlockPos first, ResourceLocation dim, long until) {}
    private static final Map<UUID, Pending> MARKING = new ConcurrentHashMap<>();
    private static final Map<UUID, Object[]> SHOWING = new ConcurrentHashMap<>(); // {building id, until}
    private static final Map<UUID, PlotMark> PLOT_MARKING = new ConcurrentHashMap<>();
    private static final Map<UUID, Object[]> PLOT_SHOWING = new ConcurrentHashMap<>(); // {building id, until}
    private static final Set<UUID> CLIENT_ACTIVE = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> CLIENT_MARKING = ConcurrentHashMap.newKeySet();

    /** Stock is kept under its old names, "intake" and "shelf", so shops set up before need no new marks and an older version still reads them. */
    private static String job(String saved) { return saved.equals("intake") || saved.equals("shelf") ? "stock" : saved; }

    public static String label(String saved) {
        String job = job(saved);
        for (int i = 0; i < JOBS.length; i++) if (JOBS[i].equals(job)) return LABELS[i];
        return job;
    }

    static int color(String saved) {
        String job = job(saved);
        for (int i = 0; i < JOBS.length; i++) if (JOBS[i].equals(job)) return COLORS[i];
        return 0xFFFFFF;
    }

    /** The jobs this kind of building uses. */
    public static List<String> jobs(String kind) {
        return switch (kind) {
            case "market", "farm" -> List.of("stock", "storage");
            case "bank" -> List.of("vault");
            case "warehouse" -> List.of("storage");
            case "dock" -> List.of("dock");
            default -> List.of();
        };
    }

    /** From the building's page: the next two clicks mark an area for this job. */
    public static String start(ServerPlayer p, String id, String job) {
        MinecraftServer server = p.getServer();
        CompoundTag b = Buildings.get(server, id);
        if (b == null) return "No such building.";
        if (!Buildings.canRun(server, p.getUUID(), id)) return "Only its manager or an official can mark storage.";
        if (!jobs(Buildings.kind(b)).contains(job(job))) return "A " + Buildings.pretty(Buildings.kind(b)) + " has no " + label(job) + ".";
        if (job.equals("vault") && !Government.can(server, p.getUUID(), Buildings.perm("bank"))) return "Only an official with the bank power can mark the coin vault.";
        PLOT_MARKING.remove(p.getUUID());
        PLOT_SHOWING.remove(p.getUUID());
        MARKING.put(p.getUUID(), new Pending(id, job.equals("stock") ? "intake" : job, null, System.currentTimeMillis() + MARK_MS));
        SHOWING.put(p.getUUID(), new Object[] {id, System.currentTimeMillis() + MARK_MS});
        syncClient(p);
        bar(p, "Marking " + label(job) + ": right-click the first corner inside " + Buildings.name(b) + " (left-click to cancel)");
        return null;
    }

    /** Starts 2-click corner selection for a new building plot. */
    public static String startNewPlot(ServerPlayer p, String kind) {
        MinecraftServer server = p.getServer();
        if (!java.util.Arrays.asList(Buildings.KINDS).contains(kind)) return "There's no building type called " + kind + ".";
        if (!Government.can(server, p.getUUID(), Buildings.perm(kind))) return "Setting up a " + Buildings.pretty(kind) + " needs the " + Buildings.perm(kind).id + " power.";
        MARKING.remove(p.getUUID());
        SHOWING.remove(p.getUUID());
        PLOT_SHOWING.remove(p.getUUID());
        PLOT_MARKING.put(p.getUUID(), new PlotMark(kind, false, null, null, System.currentTimeMillis() + MARK_MS));
        syncClient(p);
        bar(p, "New " + Buildings.pretty(kind) + ": right-click the first corner on government land (left-click to cancel)");
        return null;
    }

    /** Starts 2-click corner selection to resize an existing building plot. */
    public static String startResizePlot(ServerPlayer p, String id) {
        MinecraftServer server = p.getServer();
        CompoundTag b = Buildings.get(server, id);
        if (b == null) return "No such building.";
        if (!Government.can(server, p.getUUID(), Buildings.perm(Buildings.kind(b)))) return "Changing a building's plot needs the " + Buildings.perm(Buildings.kind(b)).id + " power.";
        if (!b.getString("dim").equals(p.serverLevel().dimension().location().toString())) return "That building is in another dimension.";
        MARKING.remove(p.getUUID());
        SHOWING.remove(p.getUUID());
        PLOT_MARKING.put(p.getUUID(), new PlotMark(id, true, null, p.serverLevel().dimension().location(), System.currentTimeMillis() + MARK_MS));
        PLOT_SHOWING.put(p.getUUID(), new Object[] {id, System.currentTimeMillis() + MARK_MS});
        syncClient(p);
        bar(p, "Resizing " + Buildings.name(b) + ": right-click the first corner on government land (left-click to cancel)");
        return null;
    }

    public static void cancel(ServerPlayer p) {
        boolean had = MARKING.remove(p.getUUID()) != null;
        had |= PLOT_MARKING.remove(p.getUUID()) != null;
        SHOWING.remove(p.getUUID());
        PLOT_SHOWING.remove(p.getUUID());
        syncClient(p);
        if (had) bar(p, "Marking stopped");
    }

    public static boolean marking(UUID id) { return MARKING.containsKey(id) || PLOT_MARKING.containsKey(id); }

    /** Outlines of this building's areas for half a minute. */
    public static void show(ServerPlayer p, String id) {
        SHOWING.put(p.getUUID(), new Object[] {id, System.currentTimeMillis() + SHOW_MS});
        syncClient(p);
    }

    /** Outlines this building's plot bounds for half a minute. */
    public static void showPlot(ServerPlayer p, String id) {
        if (Buildings.get(p.getServer(), id) != null) {
            PLOT_SHOWING.put(p.getUUID(), new Object[] {id, System.currentTimeMillis() + SHOW_MS});
            syncClient(p);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !marking(p.getUUID())) return;
        e.setCanceled(true);
        cancel(p);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClick(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != InteractionHand.MAIN_HAND) return;
        PlotMark pm = PLOT_MARKING.get(p.getUUID());
        if (pm != null) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            MinecraftServer server = p.getServer();
            if (System.currentTimeMillis() > pm.until()) { PLOT_MARKING.remove(p.getUUID()); syncClient(p); bar(p, "Plot marking timed out. Start again from the Government menu"); return; }
            BlockPos pos = e.getPos().immutable();
            ResourceLocation clickDim = p.serverLevel().dimension().location();
            var claims = dev.neoplex.core.opac.Opac.api(server).getServerClaimsManager();
            if (!Buildings.isGov(claims, clickDim, pos.getX() >> 4, pos.getZ() >> 4)) {
                bar(p, "Right-click a block on government land");
                return;
            }
            if (pm.first() == null) {
                if (pm.dim() != null && !pm.dim().equals(clickDim)) {
                    bar(p, "Right-click the first corner in the same dimension as the building");
                    return;
                }
                PLOT_MARKING.put(p.getUUID(), new PlotMark(pm.kindOrId(), pm.resize(), pos, clickDim, pm.until()));
                syncClient(p);
                bar(p, "First corner set (" + pos.toShortString() + "). Right-click the opposite corner (left-click to cancel)");
                return;
            }
            if (pm.dim() != null && !pm.dim().equals(clickDim)) {
                PLOT_MARKING.remove(p.getUUID());
                syncClient(p);
                bar(p, "Both corners must be in the same dimension. Plot marking cancelled");
                return;
            }
            PLOT_MARKING.remove(p.getUUID());
            String msg = pm.resize() ? Buildings.resizeBox(p, pm.kindOrId(), pm.first(), pos) : Buildings.createBox(p, pm.kindOrId(), pm.first(), pos);
            if (pm.resize()) showPlot(p, pm.kindOrId());
            else syncClient(p);
            bar(p, msg);
            return;
        }
        Pending m = MARKING.get(p.getUUID());
        if (m == null) return;
        e.setCanceled(true); // the click marks a corner instead of opening the chest
        e.setCancellationResult(InteractionResult.SUCCESS);
        MinecraftServer server = p.getServer();
        if (System.currentTimeMillis() > m.until()) { MARKING.remove(p.getUUID()); syncClient(p); bar(p, "Marking timed out. Start again from the building's page"); return; }
        CompoundTag b = Buildings.get(server, m.id());
        if (b == null) { MARKING.remove(p.getUUID()); syncClient(p); return; }
        BlockPos pos = e.getPos().immutable();
        if (!m.id().equals(Buildings.at(server, p.serverLevel(), pos))) { bar(p, "That's outside " + Buildings.name(b) + "'s plot"); return; }
        if (m.first() == null) {
            MARKING.put(p.getUUID(), new Pending(m.id(), m.job(), pos, m.until()));
            syncClient(p);
            bar(p, "First corner set. Right-click the opposite corner, or the same block again for one chest (left-click to cancel)");
            return;
        }
        MARKING.remove(p.getUUID());
        String msg = mark(p, m.id(), m.job(), m.first(), pos);
        show(p, m.id());
        bar(p, msg);
    }

    /** Gives every storage block in the box this job, and keeps the box so chests placed in it later join. */
    static String mark(ServerPlayer p, String id, String job, BlockPos a, BlockPos c) {
        MinecraftServer server = p.getServer();
        ServerLevel level = p.serverLevel();
        BlockPos lo = new BlockPos(Math.min(a.getX(), c.getX()), Math.min(a.getY(), c.getY()), Math.min(a.getZ(), c.getZ()));
        BlockPos hi = new BlockPos(Math.max(a.getX(), c.getX()), Math.max(a.getY(), c.getY()), Math.max(a.getZ(), c.getZ()));
        long vol = (long) (hi.getX() - lo.getX() + 1) * (hi.getY() - lo.getY() + 1) * (hi.getZ() - lo.getZ() + 1);
        if (vol > MAX_BLOCKS) return "That area is too big. Mark a smaller box";
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> halves = new HashSet<>();
        for (BlockPos q : BlockPos.betweenClosed(lo, hi)) {
            if (!id.equals(Buildings.at(server, level, q)) || !Buildings.isStorage(level, q)) continue;
            BlockPos im = q.immutable();
            BlockPos other = otherHalf(level, im);
            if (other != null && halves.contains(other)) continue; // a double chest is one container
            halves.add(im);
            found.add(im);
        }
        if (job.equals("vault")) { // a bank has one coin vault; keep the current one if it's in the box
            PPData.Counter cur = PPData.get(server).counters.get(id);
            String now = cur == null ? null : cur.intake;
            BlockPos keep = found.stream().filter(q -> Warehouse.key(level, q).equals(now)).findFirst().orElse(null);
            if (keep != null) found = List.of(keep);
            else if (found.size() > 1) found = found.subList(0, 1);
        }
        int n = 0;
        for (BlockPos q : found) if (assign(server, p.getGameProfile().getName(), p.getUUID(), id, level, q, job)) n++;
        CompoundTag b = Buildings.get(server, id);
        ListTag areas = b.getList("areas", Tag.TAG_COMPOUND);
        CompoundTag area = new CompoundTag();
        area.putString("job", job);
        area.putLong("lo", lo.asLong());
        area.putLong("hi", hi.asLong());
        areas.add(area);
        b.put("areas", areas);
        Buildings.dirty(server);
        Warehouse.refresh(server);
        Buildings.log(server, id, p.getGameProfile().getName() + " marked " + n + " " + (n == 1 ? "container" : "containers") + " as " + label(job));
        return n == 0 ? "Area marked as " + label(job) + ". Chests placed in it will join"
                : "Marked " + n + (n == 1 ? " container" : " containers") + " as " + label(job);
    }

    static BlockPos otherHalf(ServerLevel level, BlockPos pos) {
        var st = level.getBlockState(pos);
        if (!(st.getBlock() instanceof ChestBlock) || !st.hasProperty(ChestBlock.TYPE) || st.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        return pos.relative(ChestBlock.getConnectedDirection(st));
    }

    /** Takes the block off its old job in this building and gives it the new one. */
    static boolean assign(MinecraftServer server, String who, UUID whoId, String id, ServerLevel level, BlockPos pos, String job) {
        String key = Warehouse.key(level, pos);
        unlink(server, id, key);
        BlockPos other = otherHalf(level, pos);
        if (other != null) unlink(server, id, Warehouse.key(level, other));
        PPData d = PPData.get(server);
        PPData.Counter c = d.counters.get(id);
        switch (job) {
            case "intake" -> { if (c == null) return false; c.intake = Warehouse.with(c.intake, key); }
            case "shelf" -> { if (c == null) return false; c.shelf = Warehouse.with(c.shelf, key); }
            case "vault" -> {
                if (c == null) return false;
                if (c.intake != null && !c.intake.isEmpty()) Warehouse.forceLoad(server, c.intake, false);
                c.intake = key;
            }
            case "storage" -> d.vaults.add(key);
            case "dock" -> {
                CompoundTag b = Buildings.get(server, id);
                UUID owner = Buildings.manager(b) != null ? Buildings.manager(b) : whoId;
                String ownerName = d.player(owner).lastName;
                String r = Shipping.addDock(server, owner, ownerName == null ? who : ownerName, level, pos, who);
                if (r.startsWith("That block")) return false;
            }
            default -> { return false; }
        }
        if (!job.equals("dock")) Warehouse.forceLoad(server, key, true);
        d.setDirty();
        return true;
    }

    /** Takes a storage block off every job it has in this building. */
    static void unlink(MinecraftServer server, String id, String key) {
        PPData d = PPData.get(server);
        PPData.Counter c = d.counters.get(id);
        if (c != null) {
            if ("bank".equals(c.kind)) { if (key.equals(c.intake)) c.intake = null; }
            else { c.intake = Warehouse.without(c.intake, key); c.shelf = Warehouse.without(c.shelf, key); }
        }
        d.vaults.remove(key);
        Shipping.docks(server).remove(key);
        d.setDirty();
    }

    /** A chest placed inside a marked area takes that area's job (the newest area wins where they overlap). */
    static String jobAt(CompoundTag b, BlockPos pos) {
        ListTag areas = b.getList("areas", Tag.TAG_COMPOUND);
        for (int i = areas.size() - 1; i >= 0; i--) {
            CompoundTag a = areas.getCompound(i);
            BlockPos lo = BlockPos.of(a.getLong("lo")), hi = BlockPos.of(a.getLong("hi"));
            if (pos.getX() >= lo.getX() && pos.getX() <= hi.getX() && pos.getY() >= lo.getY() && pos.getY() <= hi.getY() && pos.getZ() >= lo.getZ() && pos.getZ() <= hi.getZ())
                return a.getString("job");
        }
        return null;
    }

    static void placed(ServerPlayer p, String id, ServerLevel level, BlockPos pos) {
        MinecraftServer server = p.getServer();
        CompoundTag b = Buildings.get(server, id);
        if (b == null) return;
        String job = jobAt(b, pos);
        if (job == null) {
            bar(p, "Not linked. Mark it from " + Buildings.name(b) + "'s page in the Neoplex menu (J)");
            return;
        }
        BlockPos other = otherHalf(level, pos);
        if (other != null && Buildings.storage(server, id).stream().anyMatch(s -> s[1].equals(Warehouse.key(level, other)))) return; // grew into a double chest
        if (job.equals("vault") && !Government.can(server, p.getUUID(), Buildings.perm("bank"))) return;
        if (job.equals("vault") && vaultAlive(server, id)) {
            bar(p, "This bank already has a coin vault. Mark this one to replace it");
            return;
        }
        if (assign(server, p.getGameProfile().getName(), p.getUUID(), id, level, pos, job)) {
            Warehouse.refresh(server);
            Buildings.log(server, id, p.getGameProfile().getName() + " added a " + label(job) + " container at " + pos.toShortString());
            bar(p, "Linked as " + Buildings.name(b) + "'s " + label(job));
        }
    }

    /** Areas for the menu: {job, "x, y, z to x, y, z", containers in it}. */
    public static List<String[]> areas(MinecraftServer server, String id) {
        List<String[]> out = new ArrayList<>();
        CompoundTag b = Buildings.get(server, id);
        if (b == null) return out;
        ListTag areas = b.getList("areas", Tag.TAG_COMPOUND);
        var linked = Buildings.storage(server, id);
        for (int i = 0; i < areas.size(); i++) {
            CompoundTag a = areas.getCompound(i);
            BlockPos lo = BlockPos.of(a.getLong("lo")), hi = BlockPos.of(a.getLong("hi"));
            int n = 0;
            for (String[] s : linked) {
                BlockPos q = Warehouse.pos(s[1]);
                if (q.getX() >= lo.getX() && q.getX() <= hi.getX() && q.getY() >= lo.getY() && q.getY() <= hi.getY() && q.getZ() >= lo.getZ() && q.getZ() <= hi.getZ()) n++;
            }
            out.add(new String[] {job(a.getString("job")), lo.getX() + ", " + lo.getY() + ", " + lo.getZ() + (lo.equals(hi) ? "" : " to " + hi.getX() + ", " + hi.getY() + ", " + hi.getZ()), String.valueOf(n)});
        }
        return out;
    }

    /** Where this job's containers stand that were linked one by one, outside any marked area. */
    public static List<String> loose(MinecraftServer server, String id, String job) {
        List<String> out = new ArrayList<>();
        CompoundTag b = Buildings.get(server, id);
        if (b == null) return out;
        ListTag areas = b.getList("areas", Tag.TAG_COMPOUND);
        for (String[] s : Buildings.storage(server, id)) {
            if (!s[0].startsWith(job.equals("vault") ? "Vault" : label(job))) continue;
            BlockPos q = Warehouse.pos(s[1]);
            boolean in = false;
            for (int i = 0; i < areas.size() && !in; i++) {
                BlockPos lo = BlockPos.of(areas.getCompound(i).getLong("lo")), hi = BlockPos.of(areas.getCompound(i).getLong("hi"));
                in = q.getX() >= lo.getX() && q.getX() <= hi.getX() && q.getY() >= lo.getY() && q.getY() <= hi.getY() && q.getZ() >= lo.getZ() && q.getZ() <= hi.getZ();
            }
            if (!in) out.add(q.getX() + ", " + q.getY() + ", " + q.getZ());
        }
        return out;
    }

    /** Forgets an area and unlinks the storage in it (nothing inside is touched). */
    public static String removeArea(ServerPlayer p, String id, int index) {
        MinecraftServer server = p.getServer();
        CompoundTag b = Buildings.get(server, id);
        if (b == null) return "No such building.";
        if (!Buildings.canRun(server, p.getUUID(), id)) return "Only its manager or an official can change storage.";
        ListTag areas = b.getList("areas", Tag.TAG_COMPOUND);
        if (index < 0 || index >= areas.size()) return "That area is gone already.";
        CompoundTag a = areas.getCompound(index);
        if (a.getString("job").equals("vault") && !Government.can(server, p.getUUID(), Buildings.perm("bank"))) return "Only an official with the bank power can change the coin vault.";
        BlockPos lo = BlockPos.of(a.getLong("lo")), hi = BlockPos.of(a.getLong("hi"));
        int n = 0;
        for (String[] s : Buildings.storage(server, id)) {
            BlockPos q = Warehouse.pos(s[1]);
            if (q.getX() >= lo.getX() && q.getX() <= hi.getX() && q.getY() >= lo.getY() && q.getY() <= hi.getY() && q.getZ() >= lo.getZ() && q.getZ() <= hi.getZ()) {
                unlink(server, id, s[1]);
                Warehouse.forceLoad(server, s[1], false);
                n++;
            }
        }
        areas.remove(index);
        b.put("areas", areas);
        Buildings.dirty(server);
        Warehouse.refresh(server);
        Buildings.log(server, id, p.getGameProfile().getName() + " removed a " + label(a.getString("job")) + " area (" + n + " unlinked)");
        return "Removed the " + label(a.getString("job")) + " area. " + n + (n == 1 ? " container" : " containers") + " unlinked; nothing inside was touched.";
    }

    /** Twice a second: sync Create-style selections to clients (or fall back to dust particles for older clients). */
    public static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        Set<UUID> seen = new HashSet<>();
        for (var e : SHOWING.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            Object[] v = e.getValue();
            if (p == null || now > (Long) v[1]) { SHOWING.remove(e.getKey()); if (p != null) seen.add(p.getUUID()); continue; }
            seen.add(p.getUUID());
            if (!p.connection.hasChannel(dev.neoplex.core.net.SelectionPayload.TYPE)) {
                CompoundTag b = Buildings.get(server, (String) v[0]);
                if (b == null) { SHOWING.remove(e.getKey()); continue; }
                ListTag areas = b.getList("areas", Tag.TAG_COMPOUND);
                for (int i = 0; i < areas.size(); i++) {
                    CompoundTag a = areas.getCompound(i);
                    outline(p, BlockPos.of(a.getLong("lo")), BlockPos.of(a.getLong("hi")), PLOT_COLOR);
                }
                Pending m = MARKING.get(e.getKey());
                if (m != null && m.first() != null) outline(p, m.first(), m.first(), PLOT_COLOR);
            }
        }
        for (var e : PLOT_SHOWING.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            Object[] v = e.getValue();
            if (p == null || now > (Long) v[1]) { PLOT_SHOWING.remove(e.getKey()); if (p != null) seen.add(p.getUUID()); continue; }
            seen.add(p.getUUID());
            if (!p.connection.hasChannel(dev.neoplex.core.net.SelectionPayload.TYPE)) {
                CompoundTag b = Buildings.get(server, (String) v[0]);
                if (b == null) { PLOT_SHOWING.remove(e.getKey()); continue; }
                int[] bx = Buildings.box(b);
                if (bx != null) outline(p, new BlockPos(bx[0], bx[1], bx[2]), new BlockPos(bx[3], bx[4], bx[5]), PLOT_COLOR);
                else {
                    int py = p.blockPosition().getY(), drawn = 0;
                    for (long ck : Buildings.chunks(b)) {
                        if (drawn >= 16) break;
                        int x0 = ChunkPos.getX(ck) << 4, z0 = ChunkPos.getZ(ck) << 4;
                        BlockPos lo = new BlockPos(x0, py - 1, z0), hi = new BlockPos(x0 + 15, py + 3, z0 + 15);
                        if (p.blockPosition().distSqr(lo) <= 96 * 96 || p.blockPosition().distSqr(hi) <= 96 * 96) {
                            outline(p, lo, hi, PLOT_COLOR);
                            drawn++;
                        }
                    }
                }
            }
        }
        for (var e : PLOT_MARKING.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            PlotMark pm = e.getValue();
            if (p == null || now > pm.until()) { PLOT_MARKING.remove(e.getKey()); if (p != null) seen.add(p.getUUID()); continue; }
            seen.add(p.getUUID());
            if (!p.connection.hasChannel(dev.neoplex.core.net.SelectionPayload.TYPE) && pm.first() != null) {
                outline(p, pm.first(), pm.first(), PLOT_COLOR);
            }
        }
        for (var e : MARKING.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            Pending m = e.getValue();
            if (p == null || now > m.until()) { MARKING.remove(e.getKey()); if (p != null) seen.add(p.getUUID()); continue; }
            seen.add(p.getUUID());
        }
        for (UUID uid : new ArrayList<>(CLIENT_ACTIVE)) seen.add(uid);
        for (UUID uid : new ArrayList<>(CLIENT_MARKING)) seen.add(uid);
        for (UUID uid : seen) {
            ServerPlayer p = server.getPlayerList().getPlayer(uid);
            if (p == null) { CLIENT_ACTIVE.remove(uid); CLIENT_MARKING.remove(uid); continue; }
            syncClient(p);
        }
    }

    private static void syncClient(ServerPlayer p) {
        UUID uid = p.getUUID();
        long now = System.currentTimeMillis();
        boolean activeMark = false;
        PlotMark curPm = PLOT_MARKING.get(uid);
        if (curPm != null && now <= curPm.until()) activeMark = true;
        else {
            Pending curM = MARKING.get(uid);
            if (curM != null && now <= curM.until()) activeMark = true;
        }
        if (p.connection.hasChannel(dev.neoplex.core.net.SelectionPayload.State.TYPE)) {
            if (activeMark) {
                if (CLIENT_MARKING.add(uid))
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new dev.neoplex.core.net.SelectionPayload.State(true));
            } else if (CLIENT_MARKING.remove(uid)) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new dev.neoplex.core.net.SelectionPayload.State(false));
            }
        }
        if (!p.connection.hasChannel(dev.neoplex.core.net.SelectionPayload.TYPE)) return;
        MinecraftServer server = p.getServer();
        String dim = "";
        List<dev.neoplex.core.net.SelectionPayload.Box> boxes = new ArrayList<>();
        Object[] sh = SHOWING.get(uid);
        if (sh != null && now <= (Long) sh[1]) {
            CompoundTag b = Buildings.get(server, (String) sh[0]);
            if (b != null) {
                dim = b.getString("dim");
                ListTag areas = b.getList("areas", Tag.TAG_COMPOUND);
                for (int i = 0; i < areas.size() && boxes.size() < dev.neoplex.core.net.SelectionPayload.MAX_BOXES; i++) {
                    CompoundTag a = areas.getCompound(i);
                    boxes.add(new dev.neoplex.core.net.SelectionPayload.Box(BlockPos.of(a.getLong("lo")), BlockPos.of(a.getLong("hi"))));
                }
            }
        }
        Object[] ps = PLOT_SHOWING.get(uid);
        if (ps != null && now <= (Long) ps[1]) {
            CompoundTag b = Buildings.get(server, (String) ps[0]);
            if (b != null) {
                String bdim = b.getString("dim");
                if (dim.isEmpty() || dim.equals(bdim)) {
                    dim = bdim;
                    int[] bx = Buildings.box(b);
                    if (bx != null && boxes.size() < dev.neoplex.core.net.SelectionPayload.MAX_BOXES) {
                        boxes.add(new dev.neoplex.core.net.SelectionPayload.Box(new BlockPos(bx[0], bx[1], bx[2]), new BlockPos(bx[3], bx[4], bx[5])));
                    } else {
                        int py = p.blockPosition().getY(), drawn = 0;
                        for (long ck : Buildings.chunks(b)) {
                            if (drawn >= 16 || boxes.size() >= dev.neoplex.core.net.SelectionPayload.MAX_BOXES) break;
                            int x0 = ChunkPos.getX(ck) << 4, z0 = ChunkPos.getZ(ck) << 4;
                            BlockPos lo = new BlockPos(x0, py - 1, z0), hi = new BlockPos(x0 + 15, py + 3, z0 + 15);
                            if (p.blockPosition().distSqr(lo) <= 96 * 96 || p.blockPosition().distSqr(hi) <= 96 * 96) {
                                boxes.add(new dev.neoplex.core.net.SelectionPayload.Box(lo, hi));
                                drawn++;
                            }
                        }
                    }
                }
            }
        }
        boolean hasPreview = false;
        BlockPos previewFirst = BlockPos.ZERO;
        PlotMark pm = PLOT_MARKING.get(uid);
        if (pm != null && now <= pm.until() && pm.first() != null && pm.dim() != null) {
            dim = pm.dim().toString();
            hasPreview = true;
            previewFirst = pm.first();
        } else {
            Pending m = MARKING.get(uid);
            if (m != null && now <= m.until() && m.first() != null) {
                CompoundTag b = Buildings.get(server, m.id());
                if (b != null) {
                    dim = b.getString("dim");
                    hasPreview = true;
                    previewFirst = m.first();
                }
            }
        }
        if (boxes.isEmpty() && !hasPreview) {
            if (CLIENT_ACTIVE.remove(uid)) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, dev.neoplex.core.net.SelectionPayload.EMPTY);
            }
        } else {
            CLIENT_ACTIVE.add(uid);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new dev.neoplex.core.net.SelectionPayload(dim, boxes, hasPreview, previewFirst));
        }
    }

    private static void outline(ServerPlayer p, BlockPos lo, BlockPos hi, int rgb) {
        if (p.blockPosition().distSqr(lo) > 96 * 96 && p.blockPosition().distSqr(hi) > 96 * 96) return;
        var dust = new DustParticleOptions(new Vector3f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f), 1.0f);
        double x0 = lo.getX(), y0 = lo.getY(), z0 = lo.getZ(), x1 = hi.getX() + 1, y1 = hi.getY() + 1, z1 = hi.getZ() + 1;
        double[][] corners = {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        ServerLevel level = p.serverLevel();
        int budget = 600;
        for (int[] ed : edges) {
            double[] a = corners[ed[0]], c = corners[ed[1]];
            double len = Math.max(Math.abs(c[0] - a[0]), Math.max(Math.abs(c[1] - a[1]), Math.abs(c[2] - a[2])));
            int steps = Math.max(1, (int) Math.ceil(len * 2));
            for (int s = 0; s <= steps && budget-- > 0; s++) {
                double t = s / (double) steps;
                level.sendParticles(p, dust, true, a[0] + (c[0] - a[0]) * t, a[1] + (c[1] - a[1]) * t, a[2] + (c[2] - a[2]) * t, 1, 0, 0, 0, 0);
            }
        }
    }

    static void bar(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
    }

    public static void forget(UUID id) { MARKING.remove(id); SHOWING.remove(id); PLOT_MARKING.remove(id); PLOT_SHOWING.remove(id); CLIENT_ACTIVE.remove(id); CLIENT_MARKING.remove(id); }

    public static void resetForNewWorld() { MARKING.clear(); SHOWING.clear(); PLOT_MARKING.clear(); PLOT_SHOWING.clear(); CLIENT_ACTIVE.clear(); CLIENT_MARKING.clear(); }

    private StorageMarker() {}

    /** The bank's coin vault is set and its block is still there. */
    static boolean vaultAlive(MinecraftServer server, String id) {
        PPData.Counter c = PPData.get(server).counters.get(id);
        return c != null && c.intake != null && !c.intake.isEmpty() && Warehouse.handler(server, c.intake) != null;
    }
}

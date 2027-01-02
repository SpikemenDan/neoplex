package dev.neoplex.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The land you've seen, drawn like a Minecraft map, one pixel per block. While you play, chunks the game has loaded are
 * remembered (as map colours) and saved per server and dimension, so the Land map shows everywhere you've been.
 */
final class TerrainMap {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("neoplexcore", "menu_terrain");
    private static final int MAX_CHUNKS = 60_000; // about 15 MB in memory
    private static final Map<Long, byte[]> SEEN = new HashMap<>();
    private static String loadedFor;
    private static boolean changed;
    private static int tickCount;

    private static DynamicTexture texture;
    private static int texW, texH, texOx = Integer.MIN_VALUE, texOz, texPx;
    private static long builtAt;
    private static int version, builtVersion = -1; // bumps whenever a chunk is remembered, so the picture is only rebuilt when something changed

    /** Called every client tick: every second, remembers up to 48 loaded chunks it hasn't seen, plus the ones around you. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { save(); loadedFor = null; SEEN.clear(); return; }
        if (++tickCount % 20 != 0) return;
        ensureLoaded(mc);
        ClientLevel level = mc.level;
        ChunkPos cp = mc.player.chunkPosition();
        int r = Math.min(32, mc.options.getEffectiveRenderDistance());
        int budget = 48;
        for (int ring = 0; ring <= r && budget > 0; ring++) {
            for (int dx = -ring; dx <= ring && budget > 0; dx++)
                for (int dz = -ring; dz <= ring && budget > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = cp.x + dx, z = cp.z + dz;
                    if (!loaded(level, x, z)) continue;
                    long k = ChunkPos.asLong(x, z);
                    if (ring > 1 && SEEN.containsKey(k)) continue; // close chunks refresh, far ones are done once
                    byte[] scanned = scan(level, x, z);
                    if (scanned == null) continue; // nothing in it yet
                    byte[] old = SEEN.put(k, scanned);
                    if (old == null || !java.util.Arrays.equals(old, scanned)) {
                        version++;
                        changed = true;
                    }
                    budget--;
                }
        }
        if (SEEN.size() > MAX_CHUNKS) { // forget the farthest
            var it = SEEN.keySet().iterator();
            while (SEEN.size() > MAX_CHUNKS * 9 / 10 && it.hasNext()) {
                long k = it.next();
                if (Math.abs(ChunkPos.getX(k) - cp.x) + Math.abs(ChunkPos.getZ(k) - cp.z) > 300) it.remove();
            }
        }
        if (tickCount % (20 * 120) == 0) save();
    }

    private static byte[] scan(ClientLevel level, int cx, int cz) {
        byte[] out = new byte[256];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int bx0 = cx * 16, bz0 = cz * 16;
        boolean north = loaded(level, cx, cz - 1);
        int filled = 0;
        for (int x = 0; x < 16; x++) {
            int prevY = north ? level.getHeight(Heightmap.Types.WORLD_SURFACE, bx0 + x, bz0 - 1) - 1 : Integer.MIN_VALUE;
            for (int z = 0; z < 16; z++) {
                int bx = bx0 + x, bz = bz0 + z;
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
                if (y >= level.getMinBuildHeight()) filled++;
                pos.set(bx, y, bz);
                MapColor col = level.getBlockState(pos).getMapColor(level, pos);
                int water = 0;
                while (col == MapColor.WATER && water < 12 && y > level.getMinBuildHeight()) {
                    water++;
                    pos.setY(--y);
                    if (level.getBlockState(pos).getFluidState().isEmpty()) break;
                }
                if (water > 0) { y += water; col = MapColor.WATER; }
                if (col == MapColor.NONE) col = MapColor.STONE;
                MapColor.Brightness br;
                if (col == MapColor.WATER) br = water < 3 ? MapColor.Brightness.HIGH : water < 7 ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOW;
                else br = prevY == Integer.MIN_VALUE || y == prevY ? MapColor.Brightness.NORMAL : y > prevY ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                prevY = y;
                out[z * 16 + x] = col.getPackedId(br);
            }
        }
        return filled == 0 ? null : out;
    }

    /** ClientLevel.hasChunk is true everywhere; only a chunk the server actually sent has terrain to draw. */
    static boolean loaded(ClientLevel level, int x, int z) {
        var c = level.getChunkSource().getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
        return c != null && !(c instanceof net.minecraft.world.level.chunk.EmptyLevelChunk);
    }

    /**
     * Builds the picture for the w×h chunks starting at chunk (ox, oz), px pixels a chunk (16 is one a block, fewer when the
     * map is zoomed out, so showing everything explored costs no more than showing a little). Returns false without a level.
     */
    static boolean update(int ox, int oz, int w, int h, int px) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        ensureLoaded(mc);
        long now = net.minecraft.Util.getMillis();
        int pw = w * px, ph = h * px, step = 16 / px;
        if (texture != null && pw == texW && ph == texH && px == texPx && ox == texOx && oz == texOz && (version == builtVersion || now - builtAt < 1000)) return true;
        if (texture == null || pw != texW || ph != texH) {
            if (texture != null) texture.close();
            texture = new DynamicTexture(pw, ph, false);
            mc.getTextureManager().register(ID, texture);
            texW = pw; texH = ph;
        }
        NativeImage img = texture.getPixels();
        if (img == null) return false;
        for (int cz = 0; cz < h; cz++)
            for (int cx = 0; cx < w; cx++) {
                byte[] c = SEEN.get(ChunkPos.asLong(ox + cx, oz + cz));
                for (int z = 0; z < px; z++)
                    for (int x = 0; x < px; x++) {
                        int abgr = c == null ? ((cx * px + x + cz * px + z) % 8 == 0 ? UNSEEN_LINE : UNSEEN) : average(c, x * step, z * step, step);
                        img.setPixelRGBA(cx * px + x, cz * px + z, abgr);
                    }
            }
        texture.upload();
        texOx = ox; texOz = oz; texPx = px;
        builtAt = now;
        builtVersion = version;
        return true;
    }

    /** Land you haven't seen yet: hatched paper (colours are ABGR here). */
    private static final int UNSEEN = 0xFFBCCFDC, UNSEEN_LINE = 0xFFACC0CF;

    /** The colour of a square of blocks, mixed when it's more than one. */
    private static int average(byte[] c, int x0, int z0, int n) {
        if (n == 1) return MapColor.getColorFromPackedId(c[z0 * 16 + x0] & 0xFF) | 0xFF000000;
        int r = 0, g = 0, b = 0, k = 0, skip = Math.max(1, n / 4); // 16 samples are plenty
        for (int z = z0; z < z0 + n; z += skip)
            for (int x = x0; x < x0 + n; x += skip) {
                int v = MapColor.getColorFromPackedId(c[z * 16 + x] & 0xFF);
                r += v & 255; g += v >> 8 & 255; b += v >> 16 & 255; k++;
            }
        return 0xFF000000 | b / k << 16 | g / k << 8 | r / k;
    }

    static boolean seen(int cx, int cz) { return SEEN.containsKey(ChunkPos.asLong(cx, cz)); }

    // ---- remembering between sessions

    private static String key(Minecraft mc) {
        String where;
        if (mc.getSingleplayerServer() != null) where = "world-" + mc.getSingleplayerServer().getWorldData().getLevelName();
        else if (mc.getCurrentServer() != null) where = "server-" + mc.getCurrentServer().ip;
        else where = "unknown";
        return where.replaceAll("[^A-Za-z0-9._-]", "_") + "/" + mc.level.dimension().location().toString().replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static Path file(String key) {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("neoplexcore").resolve("maps").resolve(key + ".v2.bin.gz");
    }

    private static void ensureLoaded(Minecraft mc) {
        String k = key(mc);
        if (k.equals(loadedFor)) return;
        save();
        SEEN.clear();
        version++;
        loadedFor = k;
        Path f = file(k);
        if (!Files.exists(f)) return;
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(f)))) {
            int n = in.readInt();
            for (int i = 0; i < n && i < MAX_CHUNKS; i++) {
                long pos = in.readLong();
                byte[] b = new byte[256];
                in.readFully(b);
                SEEN.put(pos, b);
            }
        } catch (IOException ignored) {}
    }

    static void reset() {
        save();
        loadedFor = null;
        SEEN.clear();
        if (texture != null) { texture.close(); texture = null; }
        texOx = Integer.MIN_VALUE;
        builtVersion = -1;
        version++;
    }

    private static final java.util.concurrent.ExecutorService SAVE_IO = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Neoplex-TerrainMap-Save");
        t.setDaemon(true);
        return t;
    });

    static void save() {
        if (!changed || loadedFor == null) return;
        changed = false;
        Path f = file(loadedFor);
        Map<Long, byte[]> snapshot = new HashMap<>(SEEN);
        SAVE_IO.execute(() -> {
            try {
                Files.createDirectories(f.getParent());
                Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
                try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp)))) {
                    out.writeInt(snapshot.size());
                    for (var e : snapshot.entrySet()) { out.writeLong(e.getKey()); out.write(e.getValue()); }
                }
                try {
                    Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ignored) {}
        });
    }

    private TerrainMap() {}
}

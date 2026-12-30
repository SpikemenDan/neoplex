package dev.neoplex.fixes.client.map;

import com.mojang.logging.LogUtils;
import net.minecraft.Util;
import org.slf4j.Logger;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** The explored cave air of one dimension: a bit per block, in one small file per 512 by 512 blocks. */
final class CaveStore {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int VERSION = 1, WORDS = 64;

    private final Path dir;
    private final Map<Long, Area> areas = new ConcurrentHashMap<>();

    CaveStore(Path dir) {
        this.dir = dir;
    }

    private static final class Area {
        final Path file;
        final Map<Integer, long[]> sections = new ConcurrentHashMap<>();
        volatile boolean dirty;

        Area(Path file) {
            this.file = file;
        }
    }

    boolean has(int x, int y, int z) {
        long[] bits = area(x, z).sections.get(section(x, y, z));
        int i = bit(x, y, z);
        return bits != null && (bits[i >> 6] >>> (i & 63) & 1) != 0;
    }

    /** @return whether this block is new. Only the game's own thread adds. */
    boolean add(int x, int y, int z) {
        Area area = area(x, z);
        long[] bits = area.sections.computeIfAbsent(section(x, y, z), k -> new long[WORDS]);
        int i = bit(x, y, z);
        long mask = 1L << (i & 63);
        if ((bits[i >> 6] & mask) != 0) return false;
        bits[i >> 6] |= mask;
        area.dirty = true;
        return true;
    }

    private static int section(int x, int y, int z) {
        return (y >> 4) << 10 | (x >> 4 & 31) << 5 | (z >> 4 & 31);
    }

    private static int bit(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | (x & 15);
    }

    private Area area(int x, int z) {
        int ax = x >> 9, az = z >> 9;
        return areas.computeIfAbsent((long) ax << 32 | az & 0xFFFFFFFFL, k -> load(dir.resolve(ax + "_" + az + ".caves")));
    }

    private static Area load(Path file) {
        Area area = new Area(file);
        if (!Files.exists(file)) return area;
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
            if (in.readInt() != VERSION) throw new IOException("unknown version");
            for (int n = in.readInt(); n > 0; n--) {
                int key = in.readInt();
                long[] bits = new long[WORDS];
                for (int i = 0; i < WORDS; i++) bits[i] = in.readLong();
                area.sections.put(key, bits);
            }
        } catch (IOException e) {
            LOG.warn("Couldn't read explored caves from {}", file, e);
        }
        return area;
    }

    void saveSoon() {
        Util.ioPool().execute(this::save);
    }

    synchronized void save() {
        for (Area area : areas.values()) {
            if (!area.dirty) continue;
            area.dirty = false;
            Path temp = area.file.resolveSibling(area.file.getFileName() + ".tmp");
            try {
                Files.createDirectories(dir);
                var sections = Map.copyOf(area.sections);
                try (var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temp))))) {
                    out.writeInt(VERSION);
                    out.writeInt(sections.size());
                    for (var e : sections.entrySet()) {
                        out.writeInt(e.getKey());
                        for (long bits : e.getValue()) out.writeLong(bits);
                    }
                }
                Files.move(temp, area.file, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                area.dirty = true;
                LOG.warn("Couldn't save explored caves to {}", area.file, e);
            }
        }
    }
}

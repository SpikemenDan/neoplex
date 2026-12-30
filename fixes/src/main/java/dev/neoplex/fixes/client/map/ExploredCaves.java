package dev.neoplex.fixes.client.map;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import xaero.map.WorldMapSession;
import xaero.map.core.XaeroWorldMapCore;
import xaero.map.world.MapDimension;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Xaero's cave view draws every cave in the loaded area. This keeps track of the caves the player has been near and
 * hides the rest from the map (see the Xaero mixins), without touching the surface map or dimensions with a roof.
 */
public final class ExploredCaves {
    private static final Logger LOG = LogUtils.getLogger();
    /** How far a cave is revealed around the player, and how many steps the air may wind to get there. */
    private static final int RADIUS = 24, STEPS = 36;
    /** Air with this much light from the sky is outdoors, not a cave. */
    private static final int OUTDOORS = 8;
    private static final int LOOK_TICKS = 10, STILL_TICKS = 60, SAVE_TICKS = 1200;

    private static final int SIZE = RADIUS * 2 + 1;
    private static final int[] seen = new int[SIZE * SIZE * SIZE];
    private static final int[] queue = new int[SIZE * SIZE * SIZE];
    private static int look;

    /** One store per dimension of the world the map is showing. Read by the map's own threads too. */
    private static final Map<ResourceKey<Level>, CaveStore> STORES = new ConcurrentHashMap<>();
    private static String worldKey;
    private static int ticks, lastLook = -STILL_TICKS;
    private static BlockPos lastPos = BlockPos.ZERO;
    private static Field minimapClean;
    private static boolean minimapChecked;

    private static boolean on;

    private ExploredCaves() {}

    /** Only called when the world map is installed, since the caves are kept per map. */
    public static void start() {
        on = true;
        NeoForge.EVENT_BUS.register(ExploredCaves.class);
    }

    // ---- what the map asks ----

    /**
     * The block the map should draw at a spot in its cave view. Air the player hasn't explored counts as rock, so the
     * map's search for a cave floor goes past it.
     */
    public static BlockState shown(Level level, BlockState state, int x, int y, int z, int skyLight) {
        if (state == null) state = Blocks.AIR.defaultBlockState();
        if (!on || skyLight >= OUTDOORS || blocks(state) || level.dimensionType().hasCeiling()) return state;
        CaveStore store = STORES.get(level.dimension());
        return store != null && store.has(x, y, z) ? state : Blocks.BLACK_CONCRETE.defaultBlockState();
    }

    public static BlockState shown(Level level, LevelChunk chunk, BlockPos local) {
        BlockState state = chunk.getBlockState(local);
        if (blocks(state)) return state;
        // sky light can arrive a moment after its chunk, so open sky is checked by height first
        if (local.getY() > chunk.getHeight(Heightmap.Types.WORLD_SURFACE, local.getX() & 15, local.getZ() & 15)) return state;
        int x = chunk.getPos().getMinBlockX() + (local.getX() & 15), z = chunk.getPos().getMinBlockZ() + (local.getZ() & 15);
        return shown(level, state, x, local.getY(), z, level.getBrightness(LightLayer.SKY, new BlockPos(x, local.getY(), z)));
    }

    /** Whether a block closes off the space behind it. */
    private static boolean blocks(BlockState state) {
        if (state.isAir()) return false;
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock) {
            return !state.getValue(BlockStateProperties.OPEN);
        }
        return state.isCollisionShapeFullBlock((BlockGetter) EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    // ---- exploring ----

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ticks++;
        if (ticks % SAVE_TICKS == 0) STORES.values().forEach(CaveStore::saveSoon);
        if (ticks % LOOK_TICKS != 0 || mc.level.dimensionType().hasCeiling()) return;
        BlockPos eye = BlockPos.containing(mc.player.getEyePosition());
        if (eye.equals(lastPos) && ticks - lastLook < STILL_TICKS) return;
        CaveStore store = store(mc.level);
        if (store == null) return;
        lastPos = eye;
        lastLook = ticks;
        explore(mc.level, eye, store);
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        forget();
    }

    private static void forget() {
        STORES.values().forEach(CaveStore::save);
        STORES.clear();
        worldKey = null;
        lastLook = -STILL_TICKS;
        ticks = 0;
    }

    /** Follows the map mod's own idea of which world this is, so the caves belong to the same map. */
    private static CaveStore store(Level level) {
        WorldMapSession session = WorldMapSession.getCurrentSession();
        if (session == null || !session.isUsable()) return null;
        String world = session.getMapProcessor().getCurrentWorldId();
        var mapWorld = session.getMapProcessor().getMapWorld();
        MapDimension dim = world == null || mapWorld == null ? null : mapWorld.getCurrentDimension();
        if (dim == null) return null;
        String part = dim.getCurrentMultiworld();
        if (mapWorld.isMultiplayer() && (part == null || part.isEmpty())) return null;
        String key = clean(world) + "/" + (part == null || part.isEmpty() ? "world" : clean(part));
        if (!key.equals(worldKey)) {
            forget();
            worldKey = key;
            for (var d : Minecraft.getInstance().getConnection().levels()) open(key, d);
            // the map may have drawn around the player before the explored caves were known
            BlockPos at = Minecraft.getInstance().player.blockPosition();
            int view = Minecraft.getInstance().options.getEffectiveRenderDistance();
            for (int x = -view; x <= view; x++) {
                for (int z = -view; z <= view; z++) {
                    int cx = (at.getX() >> 4) + x, cz = (at.getZ() >> 4) + z;
                    if (level.hasChunk(cx, cz)) redraw(level, cx, cz);
                }
            }
        }
        return open(key, level.dimension());
    }

    private static CaveStore open(String key, ResourceKey<Level> dimension) {
        return STORES.computeIfAbsent(dimension, d -> {
            Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("neoplexfixes/explored-caves");
            for (String s : key.split("/")) dir = dir.resolve(s);
            return new CaveStore(dir.resolve(clean(d.location().toString())));
        });
    }

    private static String clean(String s) {
        String c = s.replaceAll("[^A-Za-z0-9._$,-]", "_");
        return c.isEmpty() || c.startsWith(".") ? "_" + c : c;
    }

    /** Spreads out from the player through open space, never through walls. */
    private static void explore(Level level, BlockPos from, CaveStore store) {
        if (blocks(level.getBlockState(from))) return;
        look++;
        int bx = from.getX() - RADIUS, by = from.getY() - RADIUS, bz = from.getZ() - RADIUS;
        int head = 0, tail = 0, steps = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Set<Long> changed = new HashSet<>();
        int start = index(RADIUS, RADIUS, RADIUS);
        seen[start] = look;
        queue[tail++] = start;
        while (head < tail && steps++ <= STEPS) {
            int stepEnd = tail;
            while (head < stepEnd) {
                int i = queue[head++];
                int x = i / (SIZE * SIZE), y = i / SIZE % SIZE, z = i % SIZE;
                pos.set(bx + x, by + y, bz + z);
                if (level.getBrightness(LightLayer.SKY, pos) < OUTDOORS && store.add(pos.getX(), pos.getY(), pos.getZ())) {
                    changed.add(SectionPos.asLong(pos.getX() >> 4, 0, pos.getZ() >> 4));
                }
                for (int side = 0; side < 6; side++) {
                    int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
                    int ny = y + (side == 2 ? 1 : side == 3 ? -1 : 0);
                    int nz = z + (side == 4 ? 1 : side == 5 ? -1 : 0);
                    int dx = nx - RADIUS, dy = ny - RADIUS, dz = nz - RADIUS;
                    if (dx * dx + dy * dy + dz * dz > RADIUS * RADIUS) continue;
                    int n = index(nx, ny, nz);
                    if (seen[n] == look) continue;
                    seen[n] = look;
                    pos.set(bx + nx, by + ny, bz + nz);
                    if (level.isOutsideBuildHeight(pos) || !level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                    if (!blocks(level.getBlockState(pos))) queue[tail++] = n;
                }
            }
        }
        for (long c : changed) redraw(level, SectionPos.x(c), SectionPos.z(c));
    }

    private static int index(int x, int y, int z) {
        return (x * SIZE + y) * SIZE + z;
    }

    /** Has both maps draw a chunk again, the way they do after a block changes. */
    private static void redraw(Level level, int cx, int cz) {
        LevelChunk chunk = level.getChunk(cx, cz);
        try {
            XaeroWorldMapCore.ensureField();
            XaeroWorldMapCore.chunkCleanField.setBoolean(chunk, false);
            if (!minimapChecked) {
                minimapChecked = true;
                try {
                    minimapClean = LevelChunk.class.getDeclaredField("xaero_chunkClean");
                } catch (NoSuchFieldException e) {
                    LOG.debug("No minimap to redraw");
                }
            }
            if (minimapClean != null) minimapClean.setBoolean(chunk, false);
        } catch (ReflectiveOperationException e) {
            LOG.warn("Couldn't ask the map to redraw chunk {}, {}", cx, cz, e);
        }
    }
}

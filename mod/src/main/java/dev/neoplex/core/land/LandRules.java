package dev.neoplex.core.land;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.LandMath;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Which chunks can be bought, and for how much.
 * Every refusal (warrant dimension without a warrant, stronghold, buffer, decoy) returns the same
 * message, so players cannot use refusals to find the stronghold.
 */
public final class LandRules {
    /** Cache of "is this chunk near a never-claimable structure", keyed by dimension|x|z. Structures never move. */
    private static final Map<String, Boolean> STRUCTURE_CACHE = new HashMap<>();

    public enum Verdict { OK, NEEDS_WARRANT, NEEDS_LAND_WARRANT, HIDDEN }

    /** Warrant key for a Plunderer's land warrant (any dimension). */
    public static final String LAND_WARRANT = "neoplexcore:land";

    /** Today's daily fee per Plunderer-owned chunk. */
    public static long plundererFee(MinecraftServer server) {
        return Math.round(Config.PLUNDERER_LAND_FEE_PER_CHUNK.get() * PPData.get(server).payFactor);
    }

    public static boolean needsLandWarrant(MinecraftServer server, UUID player) {
        return Config.PLUNDERER_LAND_NEEDS_WARRANT.get()
                && dev.neoplex.core.rules.StatusService.status(server, player) == dev.neoplex.core.data.Status.PLUNDERER;
    }

    public static Verdict check(MinecraftServer server, UUID player, ServerLevel level, int cx, int cz) {
        String dim = level.dimension().location().toString();
        if (isDecoy(level, cx, cz) || nearForbiddenStructure(level, cx, cz)) return Verdict.HIDDEN;
        if (needsWarrant(dim) && warrantChunksLeft(server, player, dim) <= 0) return Verdict.NEEDS_WARRANT;
        if (needsLandWarrant(server, player) && warrantChunksLeft(server, player, LAND_WARRANT) <= 0) return Verdict.NEEDS_LAND_WARRANT;
        return Verdict.OK;
    }

    public static boolean needsWarrant(String dim) {
        return Config.WARRANT_DIMENSIONS.get().contains(dim);
    }

    public static int warrantChunksLeft(MinecraftServer server, UUID player, String dim) {
        Map<String, Integer> w = PPData.get(server).warrants.get(player);
        return w == null ? 0 : w.getOrDefault(dim, 0);
    }

    public static long price(MinecraftServer server, UUID player, ServerLevel level, int cx, int cz) {
        String dim = level.dimension().location().toString();
        return LandMath.price(
                Config.LAND_BASE_PRICE.get(),
                Config.LAND_PERCENT_PER_OWNED.get(),
                Opac.ownedChunks(server, player),
                hasUnopenedLoot(level, cx, cz),
                Config.LAND_LOOT_MULTIPLIER.get(),
                (needsWarrant(dim) ? Config.WARRANT_PRICE_PER_CHUNK.get() : 0)
                        + (needsLandWarrant(server, player) ? Config.PLUNDERER_WARRANT_PRICE_PER_CHUNK.get() : 0),
                Config.LAND_COMPOUND.get());
    }

    /** Decoys: a fixed, seed-based scatter of refused chunks so the real stronghold refusals blend in. */
    public static boolean isDecoy(ServerLevel level, int cx, int cz) {
        int perMille = Config.DECOY_CHUNKS_PER_1000.get();
        if (perMille <= 0) return false;
        int g = Math.max(1, Config.DECOY_GROUP_SIZE.get()); // decoys come in square groups, like a stronghold's buffer
        long gx = Math.floorDiv(cx, g), gz = Math.floorDiv(cz, g);
        long h = level.getSeed() ^ level.dimension().location().hashCode();
        h ^= gx * 0x9E3779B97F4A7C15L;
        h ^= gz * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return Math.floorMod(h, 1000) < perMille;
    }

    public static boolean nearForbiddenStructure(ServerLevel level, int cx, int cz) {
        List<? extends String> ids = Config.NEVER_CLAIMABLE_STRUCTURES.get();
        if (ids.isEmpty()) return false;
        int r = Config.STRUCTURE_BUFFER_CHUNKS.get();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (chunkTouchesStructure(level, cx + dx, cz + dz, ids)) return true;
            }
        }
        return false;
    }

    private static boolean chunkTouchesStructure(ServerLevel level, int cx, int cz, List<? extends String> ids) {
        String key = PPData.chunkKey(level.dimension().location().toString(), cx, cz);
        Boolean cached = STRUCTURE_CACHE.get(key);
        if (cached != null) return cached;
        // Structure references are written early in world generation, so this never needs a fully generated chunk.
        ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.STRUCTURE_REFERENCES, true);
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        boolean hit = false;
        for (Structure s : chunk.getAllReferences().keySet()) {
            ResourceLocation id = registry.getKey(s);
            if (id != null && ids.contains(id.toString())) {
                hit = true;
                break;
            }
        }
        STRUCTURE_CACHE.put(key, hit);
        return hit;
    }

    /** True while the chunk still has a loot chest/barrel that nobody has opened (villages, temples, etc.). */
    public static boolean hasUnopenedLoot(ServerLevel level, int cx, int cz) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null) chunk = level.getChunk(cx, cz);
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            if (be instanceof RandomizableContainer rc && rc.getLootTable() != null) return true;
        }
        return false;
    }


    public static void clearCache() {
        STRUCTURE_CACHE.clear();
    }

    private LandRules() {}
}

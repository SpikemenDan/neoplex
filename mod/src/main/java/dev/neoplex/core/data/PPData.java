package dev.neoplex.core.data;

import dev.neoplex.core.Config;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * All persistent state, saved with the overworld as data/neoplexcore.dat.
 * One file keeps backups simple: Simple Backups already copies the world folder.
 */
public final class PPData extends SavedData {
    private static final String NAME = "neoplexcore";

    public final Map<UUID, PlayerRecord> players = new HashMap<>();
    /** Price paid per claimed chunk, keyed "dimension|x|z", so unclaiming can refund a share. */
    public final Map<String, Long> landPaid = new HashMap<>();
    /** Warrants: player -> dimension -> chunks they may still claim there. */
    public final Map<UUID, Map<String, Integer>> warrants = new HashMap<>();

    /** Epoch day interest was last charged on. */
    public long lastInterestDay = -1;

    // Daily bounty
    public UUID bountyTarget;
    public int bountyTicksLeft;
    public long bountyLastStartDay = -1;
    public final List<UUID> bountyPastTargets = new ArrayList<>();

    public static PPData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PPData::new, PPData::load, null), NAME);
    }

    public PlayerRecord player(UUID id) {
        return players.computeIfAbsent(id, k -> {
            setDirty();
            return new PlayerRecord(Status.parse(Config.DEFAULT_STATUS.get(), Status.PLUNDERER));
        });
    }

    public static String chunkKey(String dim, int x, int z) {
        return dim + "|" + x + "|" + z;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag p = new CompoundTag();
        players.forEach((id, r) -> p.put(id.toString(), r.save()));
        tag.put("players", p);

        CompoundTag land = new CompoundTag();
        landPaid.forEach(land::putLong);
        tag.put("landPaid", land);

        CompoundTag w = new CompoundTag();
        warrants.forEach((id, dims) -> {
            CompoundTag d = new CompoundTag();
            dims.forEach(d::putInt);
            w.put(id.toString(), d);
        });
        tag.put("warrants", w);

        CompoundTag b = new CompoundTag();
        if (bountyTarget != null) b.putUUID("target", bountyTarget);
        b.putInt("ticksLeft", bountyTicksLeft);
        b.putLong("lastDay", bountyLastStartDay);
        ListTag past = new ListTag();
        bountyPastTargets.forEach(u -> past.add(StringTag.valueOf(u.toString())));
        b.put("past", past);
        tag.put("bounty", b);
        tag.putLong("lastInterestDay", lastInterestDay);
        return tag;
    }

    public static PPData load(CompoundTag tag, HolderLookup.Provider registries) {
        PPData d = new PPData();
        CompoundTag p = tag.getCompound("players");
        for (String k : p.getAllKeys()) d.players.put(UUID.fromString(k), PlayerRecord.load(p.getCompound(k)));

        CompoundTag land = tag.getCompound("landPaid");
        for (String k : land.getAllKeys()) d.landPaid.put(k, land.getLong(k));

        CompoundTag w = tag.getCompound("warrants");
        for (String k : w.getAllKeys()) {
            CompoundTag dims = w.getCompound(k);
            Map<String, Integer> m = new HashMap<>();
            for (String dim : dims.getAllKeys()) m.put(dim, dims.getInt(dim));
            d.warrants.put(UUID.fromString(k), m);
        }

        CompoundTag b = tag.getCompound("bounty");
        if (b.hasUUID("target")) d.bountyTarget = b.getUUID("target");
        d.bountyTicksLeft = b.getInt("ticksLeft");
        d.bountyLastStartDay = b.contains("lastDay") ? b.getLong("lastDay") : -1;
        d.lastInterestDay = tag.contains("lastInterestDay") ? tag.getLong("lastInterestDay") : -1;
        for (Tag t : b.getList("past", Tag.TAG_STRING)) d.bountyPastTargets.add(UUID.fromString(t.getAsString()));
        return d;
    }
}

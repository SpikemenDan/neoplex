package dev.neoplex.core.quest;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/** Where a dimension's flowers, saplings, pumpkins and other counted plants were put by someone, so taking them back isn't a harvest. */
final class Planted extends SavedData {
    private final Map<Block, LongOpenHashSet> at = new HashMap<>();

    private static Planted of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Planted::new, Planted::load, null), "neoplexcore_planted");
    }

    static void put(ServerLevel level, BlockPos pos, BlockState state) {
        Planted p = of(level);
        if (p.at.computeIfAbsent(state.getBlock(), b -> new LongOpenHashSet()).add(pos.asLong())) p.setDirty();
    }

    /** Whether this very block was placed; forgets it, since it's being taken. */
    static boolean take(ServerLevel level, BlockPos pos, BlockState state) {
        Planted p = of(level);
        LongOpenHashSet spots = p.at.get(state.getBlock());
        if (spots == null) return false;
        boolean top = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
        if (!spots.remove((top ? pos.below() : pos).asLong())) return false;
        p.setDirty();
        return true;
    }

    private static Planted load(CompoundTag tag, HolderLookup.Provider registries) {
        Planted p = new Planted();
        for (String k : tag.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(k);
            if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) p.at.put(BuiltInRegistries.BLOCK.get(id), new LongOpenHashSet(tag.getLongArray(k)));
        }
        return p;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        at.forEach((b, spots) -> { if (!spots.isEmpty()) tag.putLongArray(BuiltInRegistries.BLOCK.getKey(b).toString(), spots.toLongArray()); });
        return tag;
    }
}

package dev.neoplex.fixes.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.MobSpawnSettingsBuilder;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

/**
 * Biome modifier "neoplexfixes:creature_spawn_chance": multiplies how often passive animals are placed
 * when a chunk is first generated (the biome's creature generation probability), capped at {@code max}.
 * Biomes without any passive animal spawns (oceans, for example) are left alone.
 */
public record CreatureSpawnChance(HolderSet<Biome> biomes, float multiplier, float max) implements BiomeModifier {
    public static final MapCodec<CreatureSpawnChance> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(CreatureSpawnChance::biomes),
            Codec.floatRange(0f, 10f).fieldOf("multiplier").forGetter(CreatureSpawnChance::multiplier),
            Codec.floatRange(0f, 0.9999f).optionalFieldOf("max", 0.35f).forGetter(CreatureSpawnChance::max))
            .apply(i, CreatureSpawnChance::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.MODIFY || !biomes.contains(biome)) return;
        MobSpawnSettingsBuilder spawns = builder.getMobSpawnSettings();
        float chance = spawns.getProbability();
        if (chance <= 0f || spawns.getSpawner(MobCategory.CREATURE).isEmpty()) return;
        spawns.creatureGenerationProbability(Math.min(max, chance * multiplier));
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }
}

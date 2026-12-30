package dev.neoplex.fixes;

import com.mojang.serialization.MapCodec;
import dev.neoplex.fixes.client.map.ExploredCaves;
import dev.neoplex.fixes.world.CreatureSpawnChance;
import dev.neoplex.fixes.world.RetiredStations;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Crash fixes live in the mixins. This class registers the pack's world tweaks. */
@Mod("neoplexfixes")
public final class NeoplexFixes {
    private static final DeferredRegister<MapCodec<? extends BiomeModifier>> BIOME_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, "neoplexfixes");

    static {
        BIOME_MODIFIERS.register("creature_spawn_chance", () -> CreatureSpawnChance.CODEC);
    }

    public NeoplexFixes(IEventBus modBus) {
        BIOME_MODIFIERS.register(modBus);
        modBus.addListener(RetiredStations::hideFromCreative);
        NeoForge.EVENT_BUS.register(RetiredStations.class);
        NeoForge.EVENT_BUS.register(StopThreads.class);
        if (FMLEnvironment.dist.isClient() && ModList.get().isLoaded("xaeroworldmap")) ExploredCaves.start();
    }
}

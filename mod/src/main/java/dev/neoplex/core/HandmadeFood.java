package dev.neoplex.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.EmptyItemHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * All food is handmade: Create funnels, chutes and arms (and hoppers, if allowHoppers is off) can't put items into or take them out of cooking
 * stations, and Create deployers (fake players) can't use them. Players by hand, and Hands-On Delight, still can.
 * Automated crop farms are untouched (farm tax covers them).
 *
 * How: a capability provider registered ahead of the mods' own returns an empty item handler to any query that
 * comes from a side (machines), so the station's real inventory is never reached. Queries with no side (the
 * station's own code, hand interactions) fall through to the mod's handler.
 */
public final class HandmadeFood {
    private static volatile Set<BlockEntityType<?>> blocked = Collections.emptySet();

    public static void register(IEventBus modBus) {
        modBus.addListener(EventPriority.HIGHEST, HandmadeFood::onRegisterCapabilities);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void onRegisterCapabilities(RegisterCapabilitiesEvent e) {
        for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            BlockEntityType raw = type;
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, raw, (be, side) ->
                    side != null && blocked.contains(raw) && !(Config.HANDMADE_ALLOW_HOPPERS.get() && calledByHopper())
                            ? (IItemHandler) EmptyItemHandler.INSTANCE : null);
        }
    }

    private static final StackWalker WALKER = StackWalker.getInstance();

    /** Vanilla hoppers (and hopper minecarts) may feed stations when allowHoppers is on. Only walked for station queries. */
    static boolean calledByHopper() {
        return WALKER.walk(s -> s.limit(16).anyMatch(f -> {
            String c = f.getClassName();
            return c.startsWith("net.minecraft.world.level.block.entity.HopperBlockEntity")
                    || c.startsWith("net.neoforged.neoforge.items.VanillaInventoryCodeHooks")
                    || c.startsWith("net.minecraft.world.entity.vehicle.MinecartHopper");
        }));
    }

    /** Reads the station list from the config. Called at server start and on /ppadmin automation reload. */
    public static int reload() {
        Set<BlockEntityType<?>> s = Collections.newSetFromMap(new IdentityHashMap<>());
        if (Config.HANDMADE_FOOD.get()) {
            for (String id : Config.HANDMADE_STATIONS.get()) {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                if (rl != null) BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(rl).ifPresent(s::add);
            }
        }
        blocked = s;
        return s.size();
    }

    public static boolean isStation(ServerLevel level, BlockPos pos) {
        if (blocked.isEmpty()) return false;
        var be = level.getBlockEntity(pos);
        return be != null && blocked.contains(be.getType());
    }

    /** Create deployers and other machine "players" can't use a station. */
    public static boolean blocksUse(Player p, ServerLevel level, BlockPos pos) {
        return p instanceof FakePlayer && isStation(level, pos);
    }

    /** Test hook: would Create's bulk smoking cook raw beef? */
    public static String fanCooks(ServerLevel level) {
        try {
            Object t = Class.forName("com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes$SmokingType").getConstructor().newInstance();
            Object r = t.getClass().getMethod("canProcess", net.minecraft.world.item.ItemStack.class, net.minecraft.world.level.Level.class)
                    .invoke(t, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BEEF), level);
            return String.valueOf(r);
        } catch (ReflectiveOperationException | LinkageError ex) {
            return "no Create";
        }
    }

    /** Block entity types from Delight mods, for picking the station list. */
    public static List<String> delightTypes() {
        Set<String> out = new TreeSet<>();
        for (ResourceLocation rl : BuiltInRegistries.BLOCK_ENTITY_TYPE.keySet()) {
            if (rl.getNamespace().contains("delight") || rl.getNamespace().contains("handson")) {
                var t = BuiltInRegistries.BLOCK_ENTITY_TYPE.get(rl);
                out.add(rl + (blocked.contains(t) ? " (blocked)" : ""));
            }
        }
        return List.copyOf(out);
    }

    private HandmadeFood() {}
}

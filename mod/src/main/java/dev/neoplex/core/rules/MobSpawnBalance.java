package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.Gate;
import dev.neoplex.core.NeoplexCore;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

import java.util.Locale;

/**
 * Balances Overworld natural hostile mob spawns so huge deep Tectonic/YUNG caverns (Y < deepCaveY)
 * cannot consume 100% of the monster cap while players are on the surface or in upper caves.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID)
public final class MobSpawnBalance {
    private static final int VANILLA_MONSTER_CAP = 70;
    private static long lastCountTick = -100;
    private static int cachedDeepCount;
    private static int cachedUpperCount;
    private static int cachedSurfacePlayers;
    private static int cachedDeepPlayers;

    @SubscribeEvent
    public static void onPositionCheck(MobSpawnEvent.PositionCheck e) {
        if (!Gate.on || !Config.MOB_SURFACE_BALANCE.get()) return;
        if (e.getSpawnType() != MobSpawnType.NATURAL) return;
        if (e.getEntity().getType().getCategory() != MobCategory.MONSTER) return;
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;

        int deepY = Config.MOB_DEEP_Y.get();
        if (e.getY() >= deepY) return; // never throttle surface or upper caves

        MinecraftServer server = level.getServer();
        long tick = server.getTickCount();
        if (tick - lastCountTick >= 20 || tick < lastCountTick) {
            recount(level, deepY);
            lastCountTick = tick;
        }
        if (cachedSurfacePlayers <= 0) return;

        int maxDeep = deepCap();
        if (cachedDeepCount >= maxDeep) {
            e.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    private static int deepCap() {
        int fromSurface = (int) Math.floor(cachedSurfacePlayers * VANILLA_MONSTER_CAP * (Config.MOB_DEEP_SHARE_PERCENT.get() / 100.0));
        return Math.max(1, cachedDeepPlayers * VANILLA_MONSTER_CAP + fromSurface);
    }

    private static void recount(ServerLevel overworld, int deepY) {
        int deep = 0, upper = 0, surfacePlayers = 0, deepPlayers = 0;
        for (ServerPlayer p : overworld.players()) {
            if (p.isSpectator()) continue;
            if (p.getY() >= deepY) surfacePlayers++;
            else deepPlayers++;
        }
        for (var entity : overworld.getAllEntities()) {
            if (entity.getType().getCategory() != MobCategory.MONSTER || !entity.isAlive()) continue;
            if (entity instanceof net.minecraft.world.entity.Mob m && m.isPersistenceRequired()) continue;
            if (entity.getY() < deepY) deep++;
            else upper++;
        }
        cachedDeepCount = deep;
        cachedUpperCount = upper;
        cachedSurfacePlayers = surfacePlayers;
        cachedDeepPlayers = deepPlayers;
    }

    public static String report(MinecraftServer server) {
        ServerLevel ow = server.overworld();
        int deepY = Config.MOB_DEEP_Y.get();
        recount(ow, deepY);
        lastCountTick = server.getTickCount();
        int maxDeep = cachedSurfacePlayers <= 0 ? 0 : deepCap();
        return String.format(Locale.ROOT,
                "Overworld hostile mobs: %d upper (Y >= %d), %d deep (Y < %d). Surface players: %d, deep players: %d (deep cap: %d). Safe Zone mobs: %s. Balance: %s.",
                cachedUpperCount, deepY, cachedDeepCount, deepY, cachedSurfacePlayers, cachedDeepPlayers, maxDeep,
                Config.SAFE_ZONE_HOSTILE_MOBS.get() ? "ON" : "OFF",
                Config.MOB_SURFACE_BALANCE.get() ? "ON" : "OFF");
    }

    public static void resetForNewWorld() {
        lastCountTick = -100;
        cachedDeepCount = 0;
        cachedUpperCount = 0;
        cachedSurfacePlayers = 0;
        cachedDeepPlayers = 0;
    }

    private MobSpawnBalance() {}
}

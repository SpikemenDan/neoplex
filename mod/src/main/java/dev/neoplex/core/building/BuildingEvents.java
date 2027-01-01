package dev.neoplex.core.building;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.HashMap;
import java.util.Map;

/** Storage placed inside a marked area of a building takes that area's job; opening linked storage goes in the building's log. */
public final class BuildingEvents {
    private static final Map<String, Long> OPENED = new HashMap<>();

    public static void placed(ServerPlayer p, BlockPos pos) {
        var server = p.getServer();
        var level = p.serverLevel();
        String id = Buildings.at(server, level, pos);
        if (id == null || !Buildings.canRun(server, p.getUUID(), id)) return;
        BlockPos at = pos.immutable();
        server.execute(() -> { // next tick: the block entity exists by then
            if (Buildings.isStorage(level, at)) StorageMarker.placed(p, id, level, at); // only inside a marked area
        });
    }

    public static void opened(ServerPlayer p, BlockPos pos) {
        var server = p.getServer();
        var level = p.serverLevel();
        String id = Buildings.at(server, level, pos);
        if (id == null) return;
        String key = dev.neoplex.core.market.Warehouse.key(level, pos);
        for (String[] s : Buildings.storage(server, id)) {
            if (!s[1].equals(key)) continue;
            String k = p.getUUID() + key;
            long now = System.currentTimeMillis();
            Long last = OPENED.get(k);
            if (last != null && now - last < 60_000) return;
            server.execute(() -> { // after the click: land protection may have kept it closed
                if (p.containerMenu == p.inventoryMenu) return;
                OPENED.values().removeIf(at -> now - at >= 60_000);
                OPENED.put(k, now);
                Buildings.log(server, id, p.getGameProfile().getName() + " opened the " + s[0]);
            });
            return;
        }
    }

    public static void resetForNewWorld() { OPENED.clear(); }

    private BuildingEvents() {}
}

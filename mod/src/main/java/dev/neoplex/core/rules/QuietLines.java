package dev.neoplex.core.rules;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Short lines above the hotbar that would otherwise repeat in chat, each shown at most once every few seconds. */
public final class QuietLines {
    static final long GAP_MS = 4000;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    /** Someone tried to break, place, use or open something on land that isn't theirs. */
    public static void landBlocked(ServerPlayer p) {
        if (HoeArea.working()) return;
        long now = System.currentTimeMillis();
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last < GAP_MS) return;
        LAST.put(p.getUUID(), now);
        p.displayClientMessage(Component.literal("This land belongs to someone else").withColor(0xD0D0D0), true);
    }

    public static void forget(UUID id) { LAST.remove(id); }

    public static void resetForNewWorld() { LAST.clear(); }

    private QuietLines() {}
}

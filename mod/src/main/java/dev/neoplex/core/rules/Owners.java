package dev.neoplex.core.rules;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Works out which player is responsible for an entity: the player themselves, the owner of a tamed animal, or the
 * owner of a hired NPC such as a Villager Recruits recruit. Mods that don't use vanilla's OwnableEntity are found by
 * a public getOwnerUUID() method, so no compile-time dependency on them is needed.
 */
public final class Owners {
    private static final Map<Class<?>, Optional<Method>> GETTERS = new ConcurrentHashMap<>();

    /** The responsible player's id, or null for wild mobs and ownerless entities. */
    public static UUID of(Entity e) {
        if (e == null) return null;
        if (e instanceof ServerPlayer p) return p.getUUID();
        if (e instanceof OwnableEntity o) return o.getOwnerUUID();
        Optional<Method> m = GETTERS.computeIfAbsent(e.getClass(), c -> {
            try {
                Method found = c.getMethod("getOwnerUUID");
                return found.getReturnType() == UUID.class ? Optional.of(found) : Optional.empty();
            } catch (NoSuchMethodException ex) {
                return Optional.empty();
            }
        });
        if (m.isEmpty()) return null;
        try {
            return (UUID) m.get().invoke(e);
        } catch (Exception ex) {
            return null;
        }
    }

    /** The responsible player if they're online. */
    public static ServerPlayer online(Entity e) {
        UUID id = of(e);
        if (id == null || e.getServer() == null) return null;
        return e.getServer().getPlayerList().getPlayer(id);
    }

    private Owners() {}
}

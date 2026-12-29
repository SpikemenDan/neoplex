package dev.neoplex.core;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * A chest or barrel carried with Carry On is put down the moment its carrier dies, for Settlers and Drifters alike,
 * so the killer can loot it and nobody can hold it hostage by waiting on the death screen. It isn't part of the death
 * cost. Carry On itself only puts it down when the player presses Respawn. Reflection, so Core loads without Carry On.
 */
public final class CarryOnCompat {
    private static final Logger LOG = LogUtils.getLogger();

    public static void register() {
        if (!ModList.get().isLoaded("carryon")) return;
        try {
            Class<?> handler = Class.forName("tschipp.carryon.common.carry.PlacementHandler");
            Method place = handler.getMethod("placeCarried", ServerPlayer.class);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, LivingDeathEvent.class, e -> {
                if (!Gate.on || !(e.getEntity() instanceof ServerPlayer p)) return;
                try {
                    place.invoke(null, p); // does nothing when nothing is carried
                } catch (ReflectiveOperationException ex) {
                    LOG.warn("Could not put down a carried block for {}", p.getGameProfile().getName(), ex);
                }
            });
        } catch (ReflectiveOperationException ex) {
            LOG.warn("Carry On found but its placement hook is missing; carried chests drop on respawn instead", ex);
        }
    }

    private CarryOnCompat() {}
}

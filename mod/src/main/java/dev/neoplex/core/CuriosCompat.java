package dev.neoplex.core;

import com.mojang.logging.LogUtils;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.Status;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.function.Predicate;

/**
 * Protected players keep what they wear in Curios slots (the Sophisticated Backpacks back slot) on death, the same as
 * their inventory. Uses Curios' DropRulesEvent with an ALWAYS_KEEP override, so the items never reach the corpse.
 * Reflection, so Neoplex Core still loads without Curios and needs no compile dependency.
 */
public final class CuriosCompat {
    private static final Logger LOG = LogUtils.getLogger();
    public static boolean active;

    @SuppressWarnings("unchecked")
    public static void register() {
        if (!ModList.get().isLoaded("curios")) return;
        try {
            Class<? extends Event> eventClass = (Class<? extends Event>) Class.forName("top.theillusivec4.curios.api.event.DropRulesEvent");
            Class<?> ruleClass = Class.forName("top.theillusivec4.curios.api.type.capability.ICurio$DropRule");
            Object alwaysKeep = Enum.valueOf((Class<Enum>) ruleClass, "ALWAYS_KEEP");
            Method addOverride = eventClass.getMethod("addOverride", Predicate.class, ruleClass);
            Predicate<Object> everything = stack -> true;
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, eventClass, e -> {
                if (!(((LivingEvent) e).getEntity() instanceof ServerPlayer p)) return;
                if (PPData.get(p.getServer()).player(p.getUUID()).status != Status.PROTECTED) return;
                try {
                    addOverride.invoke(e, everything, alwaysKeep);
                } catch (ReflectiveOperationException ex) {
                    LOG.error("Neoplex Core: couldn't keep Curios items for {}", p.getGameProfile().getName(), ex);
                }
            });
            active = true;
            LOG.info("Neoplex Core: Protected players keep their Curios slots (backpacks) on death");
        } catch (ReflectiveOperationException | ClassCastException ex) {
            LOG.error("Neoplex Core: Curios is loaded but its drop rules couldn't be hooked; Protected players will drop Curios items", ex);
        }
    }

    private CuriosCompat() {}
}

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
                if (!Gate.on || !(((LivingEvent) e).getEntity() instanceof ServerPlayer p)) return;
                if (PPData.get(p.getServer()).player(p.getUUID()).status != Status.PROTECTED) return;
                try {
                    addOverride.invoke(e, everything, alwaysKeep);
                } catch (ReflectiveOperationException ex) {
                    LOG.error("Neoplex Core: couldn't keep Curios items for {}", p.getGameProfile().getName(), ex);
                }
            });
            active = true;
            LOG.info("Neoplex Core: Settlers keep their Curios slots (backpacks) on death");
        } catch (ReflectiveOperationException | ClassCastException ex) {
            LOG.error("Neoplex Core: Curios is loaded but its drop rules couldn't be hooked; Settlers will drop Curios items", ex);
        }
    }

    /** Everything worn in Curios slots, for the death cost. Empty without Curios. */
    public static java.util.List<net.minecraft.world.item.ItemStack> worn(ServerPlayer p) {
        java.util.List<net.minecraft.world.item.ItemStack> out = new java.util.ArrayList<>();
        if (!ModList.get().isLoaded("curios")) return out;
        try {
            Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
            Object opt = api.getMethod("getCuriosInventory", net.minecraft.world.entity.LivingEntity.class).invoke(null, p);
            if (!(opt instanceof java.util.Optional<?> o) || o.isEmpty()) return out;
            Object h = o.get().getClass().getMethod("getEquippedCurios").invoke(o.get());
            if (h instanceof net.neoforged.neoforge.items.IItemHandler items)
                for (int i = 0; i < items.getSlots(); i++) if (!items.getStackInSlot(i).isEmpty()) out.add(items.getStackInSlot(i));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            LOG.debug("Neoplex Core: couldn't read Curios slots for {}", p.getGameProfile().getName(), ex);
        }
        return out;
    }

    private CuriosCompat() {}
}

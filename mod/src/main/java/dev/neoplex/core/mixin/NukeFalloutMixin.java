package dev.neoplex.core.mixin;

import dev.neoplex.core.rules.ZoneService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;

/** Fallout plumes don't dose players standing in a Safe Zone. Reactors, waste and carried sources still do. */
@Pseudo
@Mixin(targets = "net.multyfora.sta.radiation.RadiationExposure", remap = false)
public abstract class NukeFalloutMixin {
    private static Field[] neoplex$fields;

    @Inject(method = "measure(Lnet/minecraft/world/entity/LivingEntity;)Lnet/multyfora/sta/radiation/ExposureReading;", at = @At("RETURN"), require = 0)
    private static void neoplex$noFallout(LivingEntity e, CallbackInfoReturnable<Object> cir) {
        Object r = cir.getReturnValue();
        if (r == null || !(e instanceof ServerPlayer p) || !ZoneService.inSafeZone(p)) return;
        try {
            if (neoplex$fields == null) {
                Class<?> c = r.getClass();
                neoplex$fields = new Field[]{c.getField("fallout"), c.getField("falloutOutdoor")};
            }
            for (Field f : neoplex$fields) f.setDouble(r, 0.0);
        } catch (Throwable ignored) {}
    }
}

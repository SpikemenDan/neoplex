package dev.neoplex.core.mixin;

import dev.neoplex.core.ambush.AmbushNavGuard;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Guards AMBUSH's {@code AirshipCrewCoordinates} against infinite recursion in
 * {@code PathNavigation.moveTo(DDDD)Z} when a converted crew-frame point still
 * fails the distance heuristic in {@code pointNeedsConversion}.
 */
@Pseudo
@Mixin(targets = "com.tiyunsol.ambush.AirshipCrewCoordinates", remap = false)
public abstract class AmbushCoordinatesMixin {
    @Inject(method = "pointNeedsConversion", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$stopNavRecursion(Mob mob, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (AmbushNavGuard.shouldSkipConversion(mob, x, y, z)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "worldPointInCrewFrame", at = @At("RETURN"), require = 0)
    private static void neoplex$markConvertedPoint(Mob mob, double x, double y, double z, CallbackInfoReturnable<Vec3> cir) {
        Vec3 out = cir.getReturnValue();
        if (out != null) AmbushNavGuard.markCrewFrame(mob, out.x, out.y, out.z);
    }

    @Inject(method = "rangedApproach", at = @At("RETURN"), require = 0)
    private static void neoplex$markApproachPoint(Mob mob, Entity target, Vec3 targetInCrewFrame, CallbackInfoReturnable<Vec3> cir) {
        Vec3 out = cir.getReturnValue();
        if (out != null) AmbushNavGuard.markCrewFrame(mob, out.x, out.y, out.z);
    }
}

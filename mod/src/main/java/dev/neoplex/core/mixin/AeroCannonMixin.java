package dev.neoplex.core.mixin;

import dev.neoplex.core.AeroCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Big Cannons shots damage claimed ships in Rogue Zones. */
@Pseudo
@Mixin(targets = "com.mapter.aeroclaims.compat.cbc.CBCProtectionEvents", remap = false)
public abstract class AeroCannonMixin {
    @Inject(method = "isProtectedPosition", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$rogueShips(Level level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (AeroCompat.inRogueZone(level, pos)) cir.setReturnValue(false);
    }
}

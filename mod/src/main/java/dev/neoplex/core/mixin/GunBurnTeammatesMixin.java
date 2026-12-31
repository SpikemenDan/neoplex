package dev.neoplex.core.mixin;

import dev.neoplex.core.rules.FriendlyFire;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fire rounds don't light a teammate they hit. The gun mod lights its target before it asks whether the hit counts. */
@Pseudo
@Mixin(targets = "com.nukateam.ntgl.common.foundation.entity.ProjectileEntity", remap = false)
public abstract class GunBurnTeammatesMixin {
    @Shadow public abstract Entity getOwner();

    @Inject(method = "burnEntity", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$teammates(Entity target, CallbackInfo ci) {
        if (FriendlyFire.teammates(getOwner(), target)) ci.cancel();
    }
}

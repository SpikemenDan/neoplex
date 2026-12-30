package dev.neoplex.fixes.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Only players leave ragdolls. Sable Player Ragdoll turns every mob a player kills into a
 * physics ragdoll and has no setting for it, so every mob ragdoll request is refused here.
 * Player ragdolls and Ragdoll Corpse's player corpses use other paths and are unchanged.
 */
@Pseudo
@Mixin(targets = "dev.leo.sableplayerragdoll.mob.MobRagdollAssembly", remap = false)
public abstract class NoMobRagdollMixin {
    @Inject(method = "requestLaunch", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$noMobRagdolls(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}

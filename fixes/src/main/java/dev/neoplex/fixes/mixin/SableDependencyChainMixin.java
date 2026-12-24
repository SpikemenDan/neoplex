package dev.neoplex.fixes.mixin;

import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.Collection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Physics objects are saved and unloaded together with what they touch. Leave out the ones that are already removed. */
@Mixin(value = SubLevelHelper.class, remap = false)
public abstract class SableDependencyChainMixin {
    @Inject(method = "getLoadingDependencyChain", at = @At("RETURN"))
    private static void neoplex$skipRemoved(ServerSubLevel subLevel, CallbackInfoReturnable<Collection<ServerSubLevel>> cir) {
        cir.getReturnValue().removeIf(ServerSubLevel::isRemoved);
    }
}

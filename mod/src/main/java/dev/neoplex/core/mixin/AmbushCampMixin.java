package dev.neoplex.core.mixin;

import com.google.gson.JsonObject;
import dev.neoplex.core.land.SafeTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** AMBUSH's artillery camps and other small structures are never built on or beside claimed land. */
@Pseudo
@Mixin(targets = "com.tiyunsol.ambush.MicroStructureAction", remap = false)
public abstract class AmbushCampMixin {
    @Inject(method = "clearOfPlayerBuilds", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$safeZone(ServerLevel level, BlockPos anchor, List<?> placements, JsonObject action, CallbackInfoReturnable<Boolean> cir) {
        if (SafeTerrain.near(level, anchor, 32)) cir.setReturnValue(false);
    }
}

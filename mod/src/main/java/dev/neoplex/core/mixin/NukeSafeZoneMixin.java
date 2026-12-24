package dev.neoplex.core.mixin;

import dev.neoplex.core.opac.Opac;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Split the Atom blasts leave Safe Zone blocks alone. */
@Pseudo
@Mixin(targets = "net.multyfora.sta.nuke.NukeDestruction", remap = false)
public abstract class NukeSafeZoneMixin {
    @Shadow public abstract ServerLevel level();

    @Inject(method = "set", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$safeSet(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (Opac.isSafeZone(level(), pos)) ci.cancel();
    }

    @Inject(method = "launch", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$safeLaunch(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (Opac.isSafeZone(level(), pos)) ci.cancel();
    }
}

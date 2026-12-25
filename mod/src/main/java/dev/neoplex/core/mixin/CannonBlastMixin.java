package dev.neoplex.core.mixin;

import dev.neoplex.core.land.SafeTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Big Cannons blasts don't crack or scorch blocks in Safe Zones (Open Parties and Claims already stops them breaking any). */
@Pseudo
@Mixin(targets = {"rbasamoyai.createbigcannons.munitions.ShellExplosion",
        "rbasamoyai.createbigcannons.munitions.ImpactExplosion",
        "rbasamoyai.createbigcannons.munitions.big_cannon.mortar_stone.MortarStoneExplosion"}, remap = false)
public abstract class CannonBlastMixin {
    @Inject(method = "editBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$safeZone(Level level, BlockPos pos, BlockState state, FluidState fluid, float power, CallbackInfo ci) {
        if (SafeTerrain.isProtected(level, pos)) ci.cancel();
    }
}

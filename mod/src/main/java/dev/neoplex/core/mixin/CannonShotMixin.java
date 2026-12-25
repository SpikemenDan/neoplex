package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.neoplex.core.land.SafeTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Big Cannons shots treat every block in a Safe Zone as unbreakable. */
@Pseudo
@Mixin(targets = {"rbasamoyai.createbigcannons.munitions.big_cannon.AbstractBigCannonProjectile",
        "rbasamoyai.createbigcannons.munitions.autocannon.AbstractAutocannonProjectile",
        "rbasamoyai.createbigcannons.munitions.big_cannon.shrapnel.ShrapnelBurst"}, remap = false)
public abstract class CannonShotMixin {
    @WrapOperation(method = {"calculateBlockPenetration", "onSubProjectileHitBlock"}, require = 0, at = @At(value = "INVOKE",
            target = "Lrbasamoyai/createbigcannons/munitions/ProjectileDamageHooks;canDamageTerrain(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean neoplex$safeZone(Level level, BlockPos pos, Operation<Boolean> original) {
        return !SafeTerrain.isProtected(level, pos) && original.call(level, pos);
    }
}

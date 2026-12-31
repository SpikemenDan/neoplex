package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.neoplex.core.land.SafeTerrain;
import dev.neoplex.core.rules.ZoneService;
import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Big Cannons fluid shells: lava and harmful potions follow the same Safe Zone rules as other shots, and lava lights no fires there. */
@Pseudo
@Mixin(targets = "rbasamoyai.createbigcannons.munitions.big_cannon.fluid_shell.DefaultFluidCompat", remap = false)
public abstract class CannonFluidMixin {
    @WrapOperation(method = "lavaHitEntity", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;igniteForSeconds(F)V"))
    private static void neoplex$noBurn(Entity target, float seconds, Operation<Void> original) {
        if (!ZoneService.safeFromCannons(target)) original.call(target, seconds);
    }

    @WrapOperation(method = "lavaHitEntity", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean neoplex$noHurt(Entity target, DamageSource source, float amount, Operation<Boolean> original) {
        return !ZoneService.safeFromCannons(target) && original.call(target, source, amount);
    }

    @WrapOperation(method = "potionHitEntity", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"))
    private static boolean neoplex$noPotion(LivingEntity target, MobEffectInstance effect, Operation<Boolean> original) {
        if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && ZoneService.safeFromCannons(target)) return false;
        return original.call(target, effect);
    }

    @WrapOperation(method = "spawnFire", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private static boolean neoplex$noFire(Level level, BlockPos pos, BlockState fire, Operation<Boolean> original) {
        return !SafeTerrain.isProtected(level, pos) && original.call(level, pos, fire);
    }
}

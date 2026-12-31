package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.neoplex.core.rules.ZoneService;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** The cloud a Big Cannons potion shell leaves gives nobody in a Safe Zone a harmful effect. */
@Pseudo
@Mixin(targets = "rbasamoyai.createbigcannons.munitions.GasCloudEntity", remap = false)
public abstract class CannonGasMixin {
    @WrapOperation(method = "tick", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
    private void neoplex$noInstant(MobEffect effect, Entity cloud, Entity owner, LivingEntity target, int level, double strength, Operation<Void> original) {
        if (effect.getCategory() != MobEffectCategory.HARMFUL || !ZoneService.safeFromCannons(target)) original.call(effect, cloud, owner, target, level, strength);
    }

    @WrapOperation(method = "tick", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean neoplex$noLasting(LivingEntity target, MobEffectInstance effect, Entity cloud, Operation<Boolean> original) {
        if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && ZoneService.safeFromCannons(target)) return false;
        return original.call(target, effect, cloud);
    }
}

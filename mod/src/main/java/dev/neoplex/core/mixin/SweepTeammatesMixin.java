package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.neoplex.core.rules.FriendlyFire;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A sword's sweep skips teammates. The game pushes and burns whoever it sweeps even when the hit itself is blocked. */
@Mixin(Player.class)
public abstract class SweepTeammatesMixin {
    @WrapOperation(method = "attack", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isAlliedTo(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean neoplex$teammates(Player self, Entity other, Operation<Boolean> original) {
        return original.call(self, other) || FriendlyFire.teammates(self, other);
    }
}

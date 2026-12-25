package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.entities.VillagerNobleEntity;
import dev.neoplex.core.Gate;
import dev.neoplex.core.compat.NoblePrices;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps a noble's offers at today's prices, also while its screen is open. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.entities.VillagerNobleEntity")
public abstract class VillagerNobleMixin {
    @Inject(method = "openTradeGUI", at = @At("HEAD"))
    private void neoplex$open(Player player, CallbackInfo ci) {
        VillagerNobleEntity self = (VillagerNobleEntity) (Object) this;
        if (Gate.on && !self.level().isClientSide) NoblePrices.refresh(self);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void neoplex$tick(CallbackInfo ci) {
        VillagerNobleEntity self = (VillagerNobleEntity) (Object) this;
        if (self.tickCount % 20 == 0 && Gate.on && !self.level().isClientSide) NoblePrices.refresh(self);
    }
}

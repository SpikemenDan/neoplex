package dev.neoplex.core.mixin;

import dev.neoplex.core.land.OutskirtsEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lava and water poured outside can't flow into someone's Outskirts. */
@Mixin(value = FlowingFluid.class, remap = false)
public abstract class FluidOutskirtsMixin {
    @Inject(method = "canSpreadTo", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$outskirts(BlockGetter level, BlockPos from, BlockState fromState, Direction dir, BlockPos to, BlockState toState,
            FluidState toFluid, Fluid fluid, CallbackInfoReturnable<Boolean> cir) {
        if (!OutskirtsEvents.fluidMayCross(level, from, to)) cir.setReturnValue(false);
    }
}

package dev.neoplex.core.mixin;

import dev.neoplex.core.land.OutskirtsEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fire never burns blocks away in the Outskirts. */
@Mixin(value = FireBlock.class, remap = false)
public abstract class FireOutskirtsMixin {
    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$outskirts(Level level, BlockPos pos, int chance, RandomSource random, int age, Direction face, CallbackInfo ci) {
        if (!OutskirtsEvents.fireMayBurn(level, pos)) ci.cancel();
    }
}

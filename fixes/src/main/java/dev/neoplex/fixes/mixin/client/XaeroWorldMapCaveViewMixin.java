package dev.neoplex.fixes.mixin.client;

import dev.neoplex.fixes.client.map.CaveView;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.misc.CaveStartCalculator;

/** The same for the world map, which works this out by itself when the minimap is off. */
@Mixin(value = CaveStartCalculator.class, remap = false)
public abstract class XaeroWorldMapCaveViewMixin {
    @Unique private final CaveView neoplex$view = new CaveView();

    @Inject(method = "getCaving", at = @At("RETURN"), cancellable = true)
    private void neoplex$steady(double x, double y, double z, Level world, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(neoplex$view.steady(world, x, y, z, cir.getReturnValueI()));
    }
}

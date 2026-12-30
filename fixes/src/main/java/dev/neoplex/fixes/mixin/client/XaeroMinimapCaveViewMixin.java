package dev.neoplex.fixes.mixin.client;

import dev.neoplex.fixes.client.map.CaveView;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import xaero.common.minimap.write.MinimapWriter;
import xaero.hud.minimap.module.MinimapSession;

/** Keeps the minimap's cave view steady (see CaveView). The cave view a player turns on by hand is left alone. */
@Mixin(value = MinimapWriter.class, remap = false)
public abstract class XaeroMinimapCaveViewMixin {
    @Shadow private MinimapSession minimapSession;
    @Unique private final CaveView neoplex$view = new CaveView();

    @Inject(method = "getCaving", at = @At("RETURN"), cancellable = true)
    private void neoplex$steady(double x, double y, double z, Level world, CallbackInfoReturnable<Integer> cir) {
        if (minimapSession.getProcessor().isManualCaveMode()) return;
        cir.setReturnValue(neoplex$view.steady(world, x, y, z, cir.getReturnValueI()));
    }
}

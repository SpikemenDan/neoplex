package dev.neoplex.core.mixin;

import dev.neoplex.core.client.MapBox;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.render.module.ModuleRenderContext;

/** Notes where the minimap is drawn, for the corner display. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.module.MinimapRenderer", remap = false)
public abstract class XaeroMapBoxMixin {
    @Inject(method = "render(Lxaero/hud/minimap/module/MinimapSession;Lxaero/hud/render/module/ModuleRenderContext;Lnet/minecraft/client/gui/GuiGraphics;F)V", at = @At("HEAD"), require = 0)
    private void neoplex$where(MinimapSession session, ModuleRenderContext c, GuiGraphics g, float delta, CallbackInfo ci) {
        MapBox.map(c.x, c.y, c.w, c.h);
    }
}

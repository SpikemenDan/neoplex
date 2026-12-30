package dev.neoplex.core.mixin;

import dev.neoplex.core.client.MapClaimLabel;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.hud.minimap.info.render.compile.InfoDisplayCompiler;

/** Adds whose Outskirts you're in under the minimap, where Xaero shows the claim you stand on (the Outskirts aren't claims). */
@Pseudo
@Mixin(targets = "xaero.common.minimap.highlight.DimensionHighlighterHandler", remap = false)
public abstract class XaeroOutskirtsLineMixin {
    @Inject(method = "addBlockHighlightTooltips", require = 0, at = @At("HEAD"))
    private void neoplex$outskirts(InfoDisplayCompiler lines, int x, int z, int width, boolean discovered, CallbackInfo ci) {
        Component line = MapClaimLabel.outskirts(width);
        if (line != null) lines.addLine(line);
    }
}

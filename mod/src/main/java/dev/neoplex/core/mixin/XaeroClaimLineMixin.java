package dev.neoplex.core.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/** Xaero's "current claim" line under the minimap stays one line (it used to wrap): see MapClaimLabel. */
@Pseudo
@Mixin(targets = "xaero.common.mods.pac.highlight.ClaimsHighlighter", remap = false)
public abstract class XaeroClaimLineMixin {
    @Redirect(method = "addChunkHighlightTooltips", require = 0, at = @At(value = "INVOKE",
            target = "Lxaero/lib/common/util/TextSplitter;splitTextIntoLines(Ljava/util/List;IILnet/minecraft/network/chat/FormattedText;Ljava/lang/StringBuilder;)I"))
    private int neoplex$oneLine(List<Component> dest, int width, int firstWidth, FormattedText text, StringBuilder buf) {
        dest.add(dev.neoplex.core.client.MapClaimLabel.make(text, width));
        return 1;
    }
}

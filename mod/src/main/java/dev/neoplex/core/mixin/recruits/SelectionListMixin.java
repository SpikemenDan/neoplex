package dev.neoplex.core.mixin.recruits;

import dev.neoplex.core.client.recruits.RecruitsLook;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out the dark backdrop of lists on Recruits' screens, only while one is being drawn. */
@Mixin(AbstractSelectionList.class)
public abstract class SelectionListMixin {
    @Inject(method = {"renderListBackground", "renderListSeparators"}, at = @At("HEAD"), cancellable = true)
    private void neoplex$paper(GuiGraphics g, CallbackInfo ci) { if (RecruitsLook.on) ci.cancel(); }
}

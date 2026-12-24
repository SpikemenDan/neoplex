package dev.neoplex.core.mixin.recruits;

import dev.neoplex.core.client.recruits.RecruitsLook;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Group and formation buttons are enabled when picked, so they get a coral frame instead of a plain one. */
@Pseudo
@Mixin(targets = {"com.talhanation.recruits.client.gui.group.RecruitsGroupButton", "com.talhanation.recruits.client.gui.group.RecruitsFormationButton"})
public abstract class ChoiceButtonMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void neoplex$start(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) { RecruitsLook.choice = true; }

    @Inject(method = "renderWidget", at = @At("RETURN"))
    private void neoplex$end(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) { RecruitsLook.choice = false; }
}

package dev.neoplex.core.mixin.recruits;

import dev.neoplex.core.client.recruits.RecruitsLook;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps colours and button backgrounds, only while a Recruits screen is being drawn (RecruitsLook.on). */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {
    @ModifyVariable(method = {
            "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I",
            "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I"
    }, at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int neoplex$text(int color) { return RecruitsLook.text(color); }

    @ModifyVariable(method = "fill(IIIII)V", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int neoplex$fill(int color) { return RecruitsLook.fill(color); }

    @Inject(method = "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", at = @At("HEAD"), cancellable = true)
    private void neoplex$button(ResourceLocation sprite, int x, int y, int w, int h, CallbackInfo ci) {
        if (RecruitsLook.on && RecruitsLook.button((GuiGraphics) (Object) this, sprite, x, y, w, h)) ci.cancel();
    }
}

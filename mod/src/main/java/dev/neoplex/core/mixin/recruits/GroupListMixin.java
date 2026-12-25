package dev.neoplex.core.mixin.recruits;

import dev.neoplex.core.client.recruits.RecruitsLook;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Outlines an open drop-down list, and shrinks a long picked name so it doesn't run under the arrow. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.widgets.ScrollDropDownMenu")
public abstract class GroupListMixin {
    @Shadow private boolean isOpen;
    @Shadow private int maxVisibleOptions;
    @Shadow @Final private int optionHeight;

    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void neoplex$start(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) { RecruitsLook.list = RecruitsLook.on; }

    @Inject(method = "renderWidget", at = @At("RETURN"))
    private void neoplex$end(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        RecruitsLook.list = false;
        AbstractWidget list = (AbstractWidget) (Object) this;
        if (!RecruitsLook.on || !isOpen || !list.visible) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        g.renderOutline(list.getX() - 1, list.getY() + list.getHeight(), list.getWidth() + 2, maxVisibleOptions * optionHeight + 1, 0xFF1A1A1B);
        g.pose().popPose();
    }

    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawCenteredString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
    private void neoplex$picked(GuiGraphics g, Font font, String text, int middle, int y, int color) {
        AbstractWidget list = (AbstractWidget) (Object) this;
        int wide = font.width(text), room = list.getWidth() - 20;
        if (wide <= list.getWidth() - 32) {
            g.drawCenteredString(font, text, middle, y, color);
            return;
        }
        float scale = Math.min(1, room / (float) wide);
        g.pose().pushPose();
        g.pose().translate(list.getX() + 4, y + 4 * (1 - scale), 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, true);
        g.pose().popPose();
    }
}

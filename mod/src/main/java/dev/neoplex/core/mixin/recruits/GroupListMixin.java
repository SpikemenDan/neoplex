package dev.neoplex.core.mixin.recruits;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Shrinks a long picked name in a drop-down list so it doesn't run under the arrow. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.widgets.ScrollDropDownMenu")
public abstract class GroupListMixin {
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

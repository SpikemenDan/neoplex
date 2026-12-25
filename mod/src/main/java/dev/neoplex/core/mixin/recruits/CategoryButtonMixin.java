package dev.neoplex.core.mixin.recruits;

import dev.neoplex.core.client.recruits.PanelStyle;
import dev.neoplex.core.client.recruits.RecruitsLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The command screen's page buttons become named tabs; the open one is a ribbon. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.group.RecruitsCategoryButton")
public abstract class CategoryButtonMixin extends Button {
    private CategoryButtonMixin() { super(0, 0, 0, 0, Component.empty(), b -> {}, DEFAULT_NARRATION); }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void neoplex$tab(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        if (active) PanelStyle.ribbon(g, getX(), getY(), getWidth());
        g.drawString(Minecraft.getInstance().font, getMessage(), getX() + 8, getY() + 4, active || isHovered() ? 0xFFFFFFFF : RecruitsLook.DIM, active);
        ci.cancel();
    }
}

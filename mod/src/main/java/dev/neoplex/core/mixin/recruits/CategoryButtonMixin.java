package dev.neoplex.core.mixin.recruits;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The command screen's page buttons become named tabs in the header; the open one joins the panel. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.group.RecruitsCategoryButton")
public abstract class CategoryButtonMixin extends Button {
    @Shadow private ItemStack renderItem;

    private CategoryButtonMixin() { super(0, 0, 0, 0, Component.empty(), b -> {}, DEFAULT_NARRATION); }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void neoplex$tab(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        if (active) g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0xFF23293A);
        else if (isHovered()) g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight() - 1, 0x30FFFFFF);
        g.renderFakeItem(renderItem, getX() + 5, getY() + 1);
        g.drawString(Minecraft.getInstance().font, getMessage(), getX() + 25, getY() + 5, 0xFFFFFFFF, true);
        ci.cancel();
    }
}

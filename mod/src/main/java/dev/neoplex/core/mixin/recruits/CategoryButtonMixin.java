package dev.neoplex.core.mixin.recruits;

import dev.neoplex.core.client.recruits.RecruitsLook;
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

/** The command screen's page buttons become named tabs with a coral underline. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.group.RecruitsCategoryButton")
public abstract class CategoryButtonMixin extends Button {
    @Shadow private ItemStack renderItem;

    private CategoryButtonMixin() { super(0, 0, 0, 0, Component.empty(), b -> {}, DEFAULT_NARRATION); }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void neoplex$tab(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        g.renderFakeItem(renderItem, getX(), getY() - 1);
        int color = active ? 0xFFFFFFFF : isHovered() ? 0xFFDDDDDD : RecruitsLook.DIM;
        g.drawString(Minecraft.getInstance().font, getMessage(), getX() + 20, getY() + 4, color, true);
        if (active) g.fill(getX(), getY() + 16, getX() + getWidth(), getY() + 18, RecruitsLook.CORAL);
        ci.cancel();
    }
}

package dev.neoplex.core.mixin.recruits;

import dev.neoplex.core.client.recruits.RecruitsLook;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps colours and button backgrounds, only while a Recruits screen is being drawn (RecruitsLook.on). */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {
    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true)
    private int neoplex$colorPlain(int color, Font font, String text, float x, float y, int same, boolean shadow) { return RecruitsLook.text((GuiGraphics) (Object) this, color, x, y); }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true)
    private boolean neoplex$shadowPlain(boolean shadow, Font font, String text, float x, float y, int color, boolean same) { return RecruitsLook.shadow((GuiGraphics) (Object) this, shadow, x, y); }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I", at = @At("HEAD"), argsOnly = true)
    private int neoplex$colorStyled(int color, Font font, FormattedCharSequence text, float x, float y, int same, boolean shadow) { return RecruitsLook.text((GuiGraphics) (Object) this, color, x, y); }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I", at = @At("HEAD"), argsOnly = true)
    private boolean neoplex$shadowStyled(boolean shadow, Font font, FormattedCharSequence text, float x, float y, int color, boolean same) { return RecruitsLook.shadow((GuiGraphics) (Object) this, shadow, x, y); }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I", at = @At("HEAD"), argsOnly = true)
    private Component neoplex$title(Component text) { return RecruitsLook.on ? RecruitsLook.titled(text) : text; }

    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("HEAD"))
    private void neoplex$countStart(Font font, ItemStack item, int x, int y, String text, CallbackInfo ci) { RecruitsLook.count = true; }

    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("RETURN"))
    private void neoplex$countEnd(Font font, ItemStack item, int x, int y, String text, CallbackInfo ci) { RecruitsLook.count = false; }

    @ModifyVariable(method = "fill(IIIII)V", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int neoplex$fill(int color) { return RecruitsLook.fill(color); }

    @Inject(method = "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", at = @At("HEAD"), cancellable = true)
    private void neoplex$button(ResourceLocation sprite, int x, int y, int w, int h, CallbackInfo ci) {
        if (RecruitsLook.on && RecruitsLook.button((GuiGraphics) (Object) this, sprite, x, y, w, h)) ci.cancel();
    }
}

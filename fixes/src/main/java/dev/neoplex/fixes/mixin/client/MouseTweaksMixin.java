package dev.neoplex.fixes.mixin.client;

import dev.neoplex.fixes.client.ButtonMenus;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Scrolling or dragging over a market's shelf would buy from it. Without a handler, Mouse Tweaks leaves a screen alone. */
@Pseudo
@Mixin(targets = "yalter.mousetweaks.Main", remap = false)
public abstract class MouseTweaksMixin {
    @Inject(method = "findHandler", at = @At("HEAD"), cancellable = true)
    private static void neoplex$notInButtonMenus(Screen screen, CallbackInfoReturnable<?> cir) {
        if (ButtonMenus.is(screen)) {
            cir.setReturnValue(null);
        }
    }
}

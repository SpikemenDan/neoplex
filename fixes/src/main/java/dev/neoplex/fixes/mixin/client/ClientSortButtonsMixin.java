package dev.neoplex.fixes.mixin.client;

import dev.neoplex.fixes.client.ButtonMenus;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No sort and transfer buttons in Neoplex Core's button menus, see {@link ClientSortMixin}. */
@Pseudo
@Mixin(targets = "dev.terminalmc.clientsort.client.gui.TriggerButtonManager", remap = false)
public abstract class ClientSortButtonsMixin {
    @Inject(method = "afterScreenInit", at = @At("HEAD"), cancellable = true)
    private static void neoplex$notInButtonMenus(Screen screen, CallbackInfo ci) {
        if (ButtonMenus.is(screen)) {
            ci.cancel();
        }
    }
}

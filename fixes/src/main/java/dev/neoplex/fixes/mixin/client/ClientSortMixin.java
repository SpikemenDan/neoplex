package dev.neoplex.fixes.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.neoplex.fixes.client.ButtonMenus;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** ClientSort sorts by clicking every slot, which would buy, sell or accept in Neoplex Core's button menus. */
@Pseudo
@Mixin(targets = "dev.terminalmc.clientsort.client.inventory.operator.SingleUseOperator", remap = false)
public abstract class ClientSortMixin {
    @Inject(method = "operate", at = @At("HEAD"), cancellable = true)
    private static void neoplex$notInButtonMenus(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) AbstractContainerScreen<?> screen) {
        if (ButtonMenus.is(screen)) {
            cir.setReturnValue(false);
        }
    }
}

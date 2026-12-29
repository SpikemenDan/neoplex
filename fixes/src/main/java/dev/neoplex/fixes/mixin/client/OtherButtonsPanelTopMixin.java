package dev.neoplex.fixes.mixin.client;

import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftbquests.client.gui.quests.OtherButtonsPanelTop;
import dev.neoplex.fixes.client.FinderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = OtherButtonsPanelTop.class, remap = false)
public abstract class OtherButtonsPanelTopMixin {
    @Inject(method = "addWidgets", at = @At("HEAD"))
    private void neoplex$addFinder(CallbackInfo ci) {
        Panel self = (Panel) (Object) this;
        self.add(new FinderButton(self, true));
        self.add(new FinderButton(self, false));
    }
}

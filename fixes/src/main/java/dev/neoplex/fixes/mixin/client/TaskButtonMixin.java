package dev.neoplex.fixes.mixin.client;

import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftbquests.client.gui.quests.TaskButton;
import dev.neoplex.fixes.client.QuestRecipes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TaskButton.class, remap = false)
public abstract class TaskButtonMixin {
    @Inject(method = "onClicked", at = @At("HEAD"), cancellable = true)
    private void neoplex$showRecipe(MouseButton button, CallbackInfo ci) {
        if (QuestRecipes.wants(button)) {
            QuestRecipes.show((Widget) (Object) this);
            ci.cancel();
        }
    }
}

package dev.neoplex.fixes.mixin.client;

import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestButton;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.neoplex.fixes.client.QuestRecipes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = QuestButton.class, remap = false)
public abstract class QuestButtonMixin {
    @Shadow @Final Quest quest;

    @Inject(method = "onClicked", at = @At("HEAD"), cancellable = true)
    private void neoplex$showRecipe(MouseButton button, CallbackInfo ci) {
        if (QuestRecipes.wants(button)) {
            QuestRecipes.show(quest.getTasks().stream()
                    .filter(ItemTask.class::isInstance).map(t -> ((ItemTask) t).getItemStack()).toList());
            ci.cancel();
        }
    }
}

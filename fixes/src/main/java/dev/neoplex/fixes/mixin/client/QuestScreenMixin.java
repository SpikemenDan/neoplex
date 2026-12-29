package dev.neoplex.fixes.mixin.client;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.neoplex.fixes.client.QuestFinderScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The book's own search key opens our finder. Editors keep the plain list. */
@Mixin(value = QuestScreen.class, remap = false)
public abstract class QuestScreenMixin {
    @Inject(method = "openQuestSelectionGUI", at = @At("HEAD"), cancellable = true)
    private void neoplex$openFinder(CallbackInfo ci) {
        if (ClientQuestFile.exists() && !ClientQuestFile.INSTANCE.canEdit()) {
            QuestFinderScreen.open(true);
            ci.cancel();
        }
    }
}

package dev.neoplex.fixes.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestButton;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestPanel;
import dev.ftb.mods.ftbquests.quest.Movable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A quest that hides its lines keeps them hidden under the mouse. The first two checks are "hides its lines, but is hovered". */
@Mixin(value = QuestPanel.class, remap = false)
public abstract class QuestPanelMixin {
    @Redirect(method = "drawOffsetBackground", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/client/gui/quests/QuestButton;isMouseOver()Z", ordinal = 0))
    private boolean neoplex$stayHidden(QuestButton button) {
        return false;
    }

    @Redirect(method = "drawOffsetBackground", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/client/gui/quests/QuestButton;isMouseOver()Z", ordinal = 1))
    private boolean neoplex$stayHiddenOnTop(QuestButton button) {
        return false;
    }

    /** Our pages stack several trees. A line that long runs across a whole other tree, so leave it out. */
    @Inject(method = "renderConnection", at = @At("HEAD"), cancellable = true)
    private void neoplex$skipLongLines(CallbackInfo ci, @Local(argsOnly = true, ordinal = 0) QuestButton a, @Local(argsOnly = true, ordinal = 1) QuestButton b) {
        Movable from = a.moveAndDeleteFocus();
        Movable to = b.moveAndDeleteFocus();
        if (Math.hypot(from.getX() - to.getX(), from.getY() - to.getY()) > 13) {
            ci.cancel();
        }
    }
}

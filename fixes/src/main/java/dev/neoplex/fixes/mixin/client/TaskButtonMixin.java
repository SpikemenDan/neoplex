package dev.neoplex.fixes.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.client.gui.quests.TaskButton;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.CheckmarkTask;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.neoplex.fixes.client.QuestRecipes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A finished checkmark step is a green check already, so it doesn't get a second one in the corner. */
@Mixin(value = TaskButton.class, remap = false)
public abstract class TaskButtonMixin {
    @Shadow @Final Task task;

    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftblibrary/icon/Icon;draw(Lnet/minecraft/client/gui/GuiGraphics;IIII)V", ordinal = 0))
    private void neoplex$oneCheck(Icon check, GuiGraphics graphics, int x, int y, int w, int h, Operation<Void> original) {
        if (!(task instanceof CheckmarkTask)) original.call(check, graphics, x, y, w, h);
    }

    @WrapOperation(method = "addMouseOverText", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/quest/task/Task;addMouseOverHeader(Ldev/ftb/mods/ftblibrary/util/TooltipList;Ldev/ftb/mods/ftbquests/quest/TeamData;Z)V"))
    private void neoplex$done(Task self, TooltipList list, TeamData team, boolean advanced, Operation<Void> original) {
        if (self instanceof CheckmarkTask && self.getRawTitle().isEmpty() && team.isCompleted(self)) list.add(Component.literal("Done"));
        else original.call(self, list, team, advanced);
    }

    @Inject(method = "onClicked", at = @At("HEAD"), cancellable = true)
    private void neoplex$showRecipe(MouseButton button, CallbackInfo ci) {
        if (QuestRecipes.wants(button)) {
            QuestRecipes.show((Widget) (Object) this);
            ci.cancel();
        }
    }
}

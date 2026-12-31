package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.TaskButton;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A step that counts harvests shows how far it is, like 23/64, where others show how many they need. */
@Mixin(value = TaskButton.class, remap = false)
public abstract class QuestProgressMixin {
    @WrapOperation(method = "draw", require = 0, at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/quest/task/Task;getButtonText()Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent neoplex$progress(Task task, Operation<MutableComponent> original) {
        if (!task.hasTag(QuestHarvest.TAG) || task.getMaxProgress() <= 1) return original.call(task);
        return Component.literal(ClientQuestFile.INSTANCE.selfTeamData.getProgress(task) + "/" + task.getMaxProgress());
    }
}

package dev.neoplex.core.mixin;

import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A step that counts harvests isn't filled by holding the items. */
@Mixin(value = ItemTask.class, remap = false)
public abstract class QuestStepMixin {
    @Inject(method = "submitTask", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$gatherOnly(TeamData data, ServerPlayer player, ItemStack crafted, CallbackInfo ci) {
        if (QuestHarvest.on() && ((ItemTask) (Object) this).hasTag(QuestHarvest.TAG)) ci.cancel();
    }
}

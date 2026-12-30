package dev.neoplex.fixes.mixin;

import dev.ftb.mods.ftblibrary.snbt.SNBTCompoundTag;
import dev.ftb.mods.ftbquests.quest.BaseQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.util.QuestKey;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Quest money used to be one reward per team, and FTB Quests writes down who claimed those without a player. Now that it's
 * one per player, the claims of everyone who plays alone move to their own name, or all of them would show up unclaimed.
 */
@Mixin(value = TeamData.class, remap = false)
public abstract class QuestClaimsMixin {
    @Shadow @Final private UUID teamId; // a player's own team has the player's ID
    @Shadow @Final private BaseQuestFile file;
    @Shadow @Final private Object2LongMap<QuestKey> claimedRewards;

    @Shadow
    public abstract void markDirty();

    @Inject(method = "deserializeNBT", at = @At("TAIL"))
    private void neoplex$ownClaims(SNBTCompoundTag nbt, CallbackInfo ci) {
        for (QuestKey key : List.copyOf(claimedRewards.keySet())) {
            var reward = file.getReward(key.getId());
            if (reward != null && !reward.isTeamReward() && key.equals(QuestKey.create(Util.NIL_UUID, key.getId()))) {
                claimedRewards.putIfAbsent(QuestKey.create(teamId, key.getId()), claimedRewards.removeLong(key));
                markDirty();
            }
        }
    }
}

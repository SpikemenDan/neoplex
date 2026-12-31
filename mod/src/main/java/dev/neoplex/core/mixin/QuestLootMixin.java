package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Tells a mob's own loot from things it had picked up or was carrying, for quests that count mob drops. */
@Mixin(LivingEntity.class)
public abstract class QuestLootMixin {
    @WrapMethod(method = "dropFromLootTable")
    private void neoplex$loot(DamageSource source, boolean byPlayer, Operation<Void> original) {
        QuestHarvest.loot((LivingEntity) (Object) this, () -> original.call(source, byPlayer));
    }
}

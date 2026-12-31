package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

/** What an animal drops while a player brushes it is theirs, for quests that count harvests. */
@Mixin(Player.class)
public abstract class QuestBrushMixin {
    @WrapMethod(method = "interactOn")
    private InteractionResult neoplex$brush(Entity target, InteractionHand hand, Operation<InteractionResult> original) {
        return (Object) this instanceof ServerPlayer p ? QuestHarvest.by(p, () -> original.call(target, hand)) : original.call(target, hand);
    }
}

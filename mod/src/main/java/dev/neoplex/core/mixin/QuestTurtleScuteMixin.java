package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The scute a baby turtle drops when it grows up counts for quests. */
@Mixin(Turtle.class)
public abstract class QuestTurtleScuteMixin {
    @ModifyExpressionValue(method = "ageBoundaryReached", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/Turtle;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;I)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity neoplex$scute(ItemEntity item) {
        QuestHarvest.shed((Turtle) (Object) this, item);
        return item;
    }
}

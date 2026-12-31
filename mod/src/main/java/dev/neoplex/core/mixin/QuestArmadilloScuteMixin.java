package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Scutes an armadillo sheds, by itself or when it's brushed, count for quests. */
@Mixin(Armadillo.class)
public abstract class QuestArmadilloScuteMixin {
    @ModifyExpressionValue(method = "brushOffScute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/armadillo/Armadillo;spawnAtLocation(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity neoplex$brushed(ItemEntity item) {
        QuestHarvest.shed((Armadillo) (Object) this, item);
        return item;
    }

    @ModifyExpressionValue(method = "customServerAiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/armadillo/Armadillo;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity neoplex$shed(ItemEntity item) {
        QuestHarvest.shed((Armadillo) (Object) this, item);
        return item;
    }
}

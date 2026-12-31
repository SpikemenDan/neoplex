package dev.neoplex.core.mixin;

import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Remembers placed flowers, saplings, pumpkins and the like, so breaking them again isn't a harvest. */
@Mixin(BlockItem.class)
public abstract class QuestPlantedMixin {
    @Inject(method = "placeBlock", at = @At("RETURN"))
    private void neoplex$placed(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) QuestHarvest.placed(context.getLevel(), context.getClickedPos(), state, (BlockItem) (Object) this);
    }
}

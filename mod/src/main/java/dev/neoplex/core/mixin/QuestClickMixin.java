package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.neoplex.core.quest.QuestHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** What comes off a block while a player clicks or breaks it is theirs, for quests that count harvests. */
@Mixin(ServerPlayerGameMode.class)
public abstract class QuestClickMixin {
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "useItemOn")
    private InteractionResult neoplex$use(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        return QuestHarvest.by(p, () -> original.call(p, level, stack, hand, hit));
    }

    @WrapMethod(method = "destroyBlock")
    private boolean neoplex$break(BlockPos pos, Operation<Boolean> original) {
        return QuestHarvest.by(player, () -> original.call(pos));
    }
}

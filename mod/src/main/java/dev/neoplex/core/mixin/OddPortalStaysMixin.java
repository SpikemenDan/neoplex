package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.neoplex.core.rules.OddPortal;
import net.minecraft.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** An oddly shaped Nether portal stays lit while its frame is closed, and people come out of it where there's room to stand. */
@Mixin(NetherPortalBlock.class)
public abstract class OddPortalStaysMixin {
    @WrapOperation(method = "updateShape", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/portal/PortalShape;isComplete()Z"))
    private boolean neoplex$anyShape(PortalShape shape, Operation<Boolean> original, @Local(argsOnly = true, ordinal = 0) BlockState state,
                                     @Local(argsOnly = true) LevelAccessor level, @Local(argsOnly = true, ordinal = 0) BlockPos pos) {
        return original.call(shape) || OddPortal.holds(level, pos, state.getValue(NetherPortalBlock.AXIS));
    }

    @ModifyVariable(method = "createDimensionTransition", at = @At("HEAD"), argsOnly = true)
    private static BlockUtil.FoundRectangle neoplex$landing(BlockUtil.FoundRectangle exit, @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) Entity entity) {
        return OddPortal.landing(level, exit, entity.getBbHeight());
    }
}

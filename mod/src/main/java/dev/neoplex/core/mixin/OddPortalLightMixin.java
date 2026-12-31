package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.neoplex.core.rules.OddPortal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.portal.PortalShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

/** Fire lights a Nether portal of any closed shape, once the game found no rectangle there. */
@Mixin(PortalShape.class)
public abstract class OddPortalLightMixin {
    @ModifyReturnValue(method = "findEmptyPortalShape", at = @At("RETURN"))
    private static Optional<PortalShape> neoplex$anyShape(Optional<PortalShape> found, LevelAccessor level, BlockPos pos, Direction.Axis axis) {
        return found.isPresent() ? found : OddPortal.toLight(level, pos, axis);
    }
}

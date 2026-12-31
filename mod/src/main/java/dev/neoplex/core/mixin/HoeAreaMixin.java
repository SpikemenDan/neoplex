package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.neoplex.core.rules.HoeArea;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Breaking a natural leaf or wild plant with a hoe clears the ones around it, once the block itself really broke. */
@Mixin(ServerPlayerGameMode.class)
public abstract class HoeAreaMixin {
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock")
    private boolean neoplex$hoeArea(BlockPos pos, Operation<Boolean> original) {
        var swing = HoeArea.before(player, pos);
        boolean broke = original.call(pos);
        if (broke && swing != null) HoeArea.after(swing);
        return broke;
    }
}

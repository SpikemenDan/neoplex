package dev.neoplex.core.mixin;

import dev.neoplex.core.gov.Law;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A Sheriff with a break warrant on the land's owner can mine there despite Open Parties and Claims' protection. */
@Pseudo
@Mixin(targets = "xaero.pac.common.event.CommonEvents", remap = false)
public abstract class OpacBreakMixin {
    @Inject(method = "onLeftClickBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$warrantMine(Level level, BlockPos pos, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (player instanceof ServerPlayer p && Law.mayBreak(p, pos)) cir.setReturnValue(false);
    }

    @Inject(method = "onDestroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$warrantBreak(LevelAccessor level, BlockPos pos, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (player instanceof ServerPlayer p && Law.mayBreak(p, pos)) { Law.logBreak(p, pos); cir.setReturnValue(false); }
    }
}

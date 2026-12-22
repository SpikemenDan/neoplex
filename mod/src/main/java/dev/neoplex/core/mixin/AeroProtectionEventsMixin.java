package dev.neoplex.core.mixin;

import dev.neoplex.core.AeroCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Claimed ships aren't protected from players or explosions in Rogue Zones. */
@Pseudo
@Mixin(targets = "com.mapter.aeroclaims.protect.ProtectionEvents", remap = false)
public abstract class AeroProtectionEventsMixin {
    @Inject(method = "isClaimProtected", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$rogueShips(ServerPlayer player, BlockPos pos, String key, CallbackInfoReturnable<Boolean> cir) {
        if (AeroCompat.inRogueZone(player.serverLevel(), pos)) cir.setReturnValue(false);
    }

    @Inject(method = "lambda$onExplosionDetonate$0", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$rogueShipExplosions(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (AeroCompat.inRogueZone(level, pos)) cir.setReturnValue(false);
    }
}

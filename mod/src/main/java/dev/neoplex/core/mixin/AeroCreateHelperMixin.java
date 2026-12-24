package dev.neoplex.core.mixin;

import dev.neoplex.core.AeroCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Create wrenches, glue and other tools work on claimed ships in Rogue Zones. */
@Pseudo
@Mixin(targets = "com.mapter.aeroclaims.protect.CreateProtectionHelper", remap = false)
public abstract class AeroCreateHelperMixin {
    @Inject(method = "isBlockAccessAllowed", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$rogueShips(BlockPos pos, ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (dev.neoplex.core.gov.Law.lockedOut(player, pos)) cir.setReturnValue(false);
        else if (AeroCompat.inRogueZone(player.serverLevel(), pos) || dev.neoplex.core.gov.Law.mayUseShip(player, pos)) cir.setReturnValue(true);
    }
}

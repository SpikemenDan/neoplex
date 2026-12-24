package dev.neoplex.core.mixin;

import dev.neoplex.core.AeroCompat;
import dev.neoplex.core.gov.Law;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Claimed ships aren't protected from players or explosions in Rogue Zones. In safe zones only the owner's team, or
 * the Sheriff with a warrant, can touch them; impounded ships are locked until the impound fee is paid.
 */
@Pseudo
@Mixin(targets = "com.mapter.aeroclaims.protect.ProtectionEvents", remap = false)
public abstract class AeroProtectionEventsMixin {
    @Inject(method = "isClaimProtected", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$rogueShips(ServerPlayer player, BlockPos pos, String key, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (Law.lockedOut(player, pos)) { cir.setReturnValue(true); return; }
        if (AeroCompat.inRogueZone(player.serverLevel(), pos)) { cir.setReturnValue(false); return; }
        if (Law.mayBreak(player, pos)) { Law.logBreak(player, pos); cir.setReturnValue(false); }
    }

    @Inject(method = "onRightClickBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$shipUse(PlayerInteractEvent.RightClickBlock e, CallbackInfo ci) {
        if (!dev.neoplex.core.Gate.on) return;
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (Law.lockedOut(p, e.getPos())) { e.setCanceled(true); ci.cancel(); return; }
        if (Law.mayUseShip(p, e.getPos())) ci.cancel(); // Sheriff with a move warrant: skip AeroClaims' block
    }

    @Inject(method = "onBlockBreak", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$impoundBreak(BlockEvent.BreakEvent e, CallbackInfo ci) {
        if (!dev.neoplex.core.Gate.on) return;
        if (e.getPlayer() instanceof ServerPlayer p && Law.lockedOut(p, e.getPos())) { e.setCanceled(true); ci.cancel(); }
    }

    @Inject(method = "lambda$onExplosionDetonate$0", at = @At("HEAD"), cancellable = true, require = 0)
    private static void neoplex$rogueShipExplosions(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (AeroCompat.inRogueZone(level, pos)) cir.setReturnValue(false);
    }
}

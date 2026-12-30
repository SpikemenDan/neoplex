package dev.neoplex.core.mixin;

import dev.neoplex.core.land.LandAccess;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.pac.common.server.player.config.IPlayerConfig;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigOptionSpecAPI;

import java.util.UUID;

/** Players an owner blocked get none of the exceptions the owner made for others. */
@Pseudo
@Mixin(targets = "xaero.pac.common.server.claims.protection.ChunkProtection", remap = false)
public abstract class OpacBlockedMixin {
    @Inject(method = "checkPlayerGroupExceptionOption(Ljava/lang/String;Lxaero/pac/common/server/player/config/api/v2/IPlayerConfigOptionSpecAPI;Lxaero/pac/common/server/player/config/IPlayerConfig;Lnet/minecraft/world/entity/Entity;Ljava/util/UUID;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$blocked(String group, IPlayerConfigOptionSpecAPI<String> option, IPlayerConfig claim, Entity accessor, UUID accessorId, CallbackInfoReturnable<Boolean> cir) {
        if (dev.neoplex.core.Gate.on && LandAccess.isBlocked(claim, accessor, accessorId)) cir.setReturnValue(false);
    }
}

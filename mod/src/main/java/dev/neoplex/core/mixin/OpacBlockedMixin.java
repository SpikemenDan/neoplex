package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.neoplex.core.land.LandAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;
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
            at = @At("HEAD"), cancellable = true)
    private void neoplex$blocked(String group, IPlayerConfigOptionSpecAPI<String> option, IPlayerConfig claim, Entity accessor, UUID accessorId, CallbackInfoReturnable<Boolean> cir) {
        if (dev.neoplex.core.Gate.on && LandAccess.isBlocked(claim, accessor, accessorId)) cir.setReturnValue(false);
    }

    /** Some government land is for its staff alone, whatever its land access says. */
    @WrapOperation(method = "blockAccessCheck", at = @At(value = "INVOKE",
            target = "Lxaero/pac/common/server/claims/protection/ChunkProtection;checkPlayerGroupExceptionOption(Lxaero/pac/common/server/player/config/api/v2/IPlayerConfigOptionSpecAPI;Lxaero/pac/common/server/player/config/IPlayerConfig;Lnet/minecraft/world/entity/Entity;Ljava/util/UUID;)Z"))
    private boolean neoplex$staffOnly(@Coerce Object self, IPlayerConfigOptionSpecAPI<String> option, IPlayerConfig claim, Entity accessor, UUID accessorId, Operation<Boolean> original,
                                      @Local(argsOnly = true) ResourceLocation dim, @Local(argsOnly = true) BlockPos pos) {
        return original.call(self, option, claim, accessor, accessorId) && !(dev.neoplex.core.Gate.on && LandAccess.noOpening(claim, option, dim, pos, accessor, accessorId));
    }

    /** Government staff can place single and multi-block structures (beds, doors, vaults, silos) on government land. */
    @Inject(method = "onEntityPlaceBlock(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Z",
            at = @At("HEAD"), cancellable = true)
    private void neoplex$govMultiPlace(Entity entity, net.minecraft.server.level.ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (dev.neoplex.core.Gate.on && entity instanceof net.minecraft.server.level.ServerPlayer p
                && dev.neoplex.core.gov.Government.worksOnGovLand(p, pos)) cir.setReturnValue(false);
    }

    @Inject(method = "onEntityPlaceBlock(Lxaero/pac/common/server/IServerData;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lxaero/pac/common/server/player/config/api/v2/IPlayerConfigOptionSpecAPI;)Z",
            at = @At("HEAD"), cancellable = true)
    private void neoplex$govPlaceCheck(@Coerce Object serverData, net.minecraft.world.level.block.state.BlockState blockState, Entity entity,
                                       net.minecraft.server.level.ServerLevel level, BlockPos pos, IPlayerConfigOptionSpecAPI<String> option, CallbackInfoReturnable<Boolean> cir) {
        if (dev.neoplex.core.Gate.on && entity instanceof net.minecraft.server.level.ServerPlayer p
                && dev.neoplex.core.gov.Government.worksOnGovLand(p, pos)) cir.setReturnValue(false);
    }
}

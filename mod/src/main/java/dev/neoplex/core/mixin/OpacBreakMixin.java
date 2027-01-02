package dev.neoplex.core.mixin;

import dev.neoplex.core.gov.Government;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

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

/** Exceptions to Open Parties and Claims protection: a Sheriff with a break warrant, and government staff on government land. */
@Pseudo
@Mixin(targets = "xaero.pac.common.event.CommonEvents", remap = false)
public abstract class OpacBreakMixin {
    @Inject(method = "onLeftClickBlock", at = @At("HEAD"), cancellable = true)
    private void neoplex$warrantMine(Level level, BlockPos pos, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (player instanceof ServerPlayer p && (Law.mayBreak(p, pos) || Government.worksOnGovLand(p, pos))) cir.setReturnValue(false);
    }

    @Inject(method = "onDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void neoplex$warrantBreak(LevelAccessor level, BlockPos pos, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (player instanceof ServerPlayer p && Government.worksOnGovLand(p, pos)) { cir.setReturnValue(false); return; }
        if (player instanceof ServerPlayer p && Law.mayBreak(p, pos)) { Law.logBreak(p, pos); cir.setReturnValue(false); }
    }

    @Inject(method = "onRightClickBlock", at = @At("HEAD"), cancellable = true)
    private void neoplex$govUse(Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (player instanceof ServerPlayer p && (Government.worksOnGovLand(p, pos)
                || (hit != null && Government.worksOnGovLand(p, pos.relative(hit.getDirection())))))
            cir.setReturnValue(false);
    }

    @Inject(method = "onItemRightClick", at = @At("HEAD"), cancellable = true)
    private void neoplex$govItem(Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (!(player instanceof ServerPlayer p) || !Government.works(p.getServer(), p.getUUID())) return;
        if (pos != null ? Government.worksOnGovLand(p, pos) : Government.worksOnGovLand(p, p.blockPosition()))
            cir.setReturnValue(false);
    }

    @Inject(method = "onBucketUse", at = @At("HEAD"), cancellable = true)
    private void neoplex$govBucket(Entity entity, Level level, net.minecraft.world.phys.HitResult hit, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (!(entity instanceof ServerPlayer p) || !Government.works(p.getServer(), p.getUUID())) return;
        boolean ok = hit instanceof BlockHitResult bhr
                ? (Government.worksOnGovLand(p, bhr.getBlockPos()) || Government.worksOnGovLand(p, bhr.getBlockPos().relative(bhr.getDirection())))
                : Government.worksOnGovLand(p, p.blockPosition());
        if (ok) cir.setReturnValue(false);
    }

    @Inject(method = "onEntityPlaceBlock", at = @At("HEAD"), cancellable = true)
    private void neoplex$govPlace(LevelAccessor level, BlockPos pos, Entity entity, BlockState placed, BlockState replaced, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (entity instanceof ServerPlayer p && Government.worksOnGovLand(p, pos)) cir.setReturnValue(false);
    }

    @Inject(method = "onEntityAttack", at = @At("HEAD"), cancellable = true)
    private void neoplex$govAttackEntity(Player player, Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (player instanceof ServerPlayer p && target != null && Government.worksOnGovLand(p, target.blockPosition()))
            cir.setReturnValue(false);
    }

    @Inject(method = "onEntityInteract", at = @At("HEAD"), cancellable = true)
    private void neoplex$govInteractEntity(Entity entity, Entity target, InteractionHand hand, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (entity instanceof ServerPlayer p && target != null && Government.worksOnGovLand(p, target.blockPosition()))
            cir.setReturnValue(false);
    }

    @Inject(method = "onInteractEntitySpecific", at = @At("HEAD"), cancellable = true)
    private void neoplex$govInteractEntitySpecific(Entity entity, Entity target, InteractionHand hand, CallbackInfoReturnable<Boolean> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (entity instanceof ServerPlayer p && target != null && Government.worksOnGovLand(p, target.blockPosition()))
            cir.setReturnValue(false);
    }
}

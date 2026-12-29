package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.neoplex.core.land.OutskirtsEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Strangers can't scoop up or pour out water and lava in someone's Outskirts. */
@Mixin(value = BucketItem.class, remap = false)
public abstract class BucketOutskirtsMixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;mayInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean neoplex$scoop(Level level, Player player, BlockPos pos, Operation<Boolean> original) {
        return original.call(level, player, pos) && OutskirtsEvents.mayChange(player, level, pos);
    }

    @Inject(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$pour(Player player, Level level, BlockPos pos, BlockHitResult hit, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (player != null && !OutskirtsEvents.mayChange(player, level, pos)) cir.setReturnValue(false);
    }
}

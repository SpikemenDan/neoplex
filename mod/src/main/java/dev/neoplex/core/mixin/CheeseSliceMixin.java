package dev.neoplex.core.mixin;

import dev.neoplex.core.market.Vintage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A slice cut from a placed Meadow cheese wheel keeps the wheel's Vintage. */
@Pseudo
@Mixin(targets = "net.satisfy.meadow.core.block.CheeseWheelBlock", remap = false)
public abstract class CheeseSliceMixin {
    @ModifyArg(method = "tryEat", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;popResourceFromFace(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/item/ItemStack;)V"), index = 3, require = 0)
    private ItemStack neoplex$slice(Level level, BlockPos pos, Direction face, ItemStack slice) {
        if (!dev.neoplex.core.Gate.on) return slice;
        return Vintage.fromPlaced(level, pos, slice);
    }

    @Inject(method = "tryEat", at = @At("RETURN"), require = 0)
    private void neoplex$bitten(net.minecraft.world.level.LevelAccessor level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
                                net.minecraft.world.entity.player.Player player, CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (!dev.neoplex.core.Gate.on) return;
        if (level instanceof Level l) Vintage.afterBite(l, pos);
    }
}

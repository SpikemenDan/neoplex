package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.neoplex.core.Gate;
import dev.neoplex.core.rules.HoeArea;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Right Click Harvest with a better hoe picks the ripe crops around the clicked one. Each is picked by that mod itself,
 * so land access, farm tax, replanting and wear are the same as clicking it. Its own radius setting only goes to 2.
 */
@Pseudo
@Mixin(targets = "io.github.jamalam360.rightclickharvest.RightClickHarvest", remap = false)
public abstract class RightClickHarvestAreaMixin {
    @WrapMethod(method = "onBlockUse", require = 0)
    private static InteractionResult neoplex$area(Player player, Level level, InteractionHand hand, BlockHitResult hit, boolean initialCall, Operation<InteractionResult> original) {
        boolean area = initialCall && Gate.on && player instanceof ServerPlayer && HoeArea.fieldCrop(level.getBlockState(hit.getBlockPos()));
        InteractionResult result = original.call(player, level, hand, hit, initialCall);
        if (area && result == InteractionResult.SUCCESS)
            HoeArea.crops((ServerPlayer) player, hit.getBlockPos(), q -> original.call(player, level, hand, hit.withPosition(q), false));
        return result;
    }

    /** That mod does nothing while sneaking; with a hoe, sneaking picks just the one plant. */
    @WrapOperation(method = "onBlockUse", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isCrouching()Z"))
    private static boolean neoplex$sneakPicksOne(Player player, Operation<Boolean> original) {
        boolean rules = Gate.on || player.level().isClientSide && ServerLifecycleHooks.getCurrentServer() == null; // a server's rules aren't known to its players' games
        return original.call(player) && !(rules && player.getMainHandItem().is(ItemTags.HOES));
    }
}

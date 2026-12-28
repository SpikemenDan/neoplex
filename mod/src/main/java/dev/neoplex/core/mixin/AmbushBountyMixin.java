package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.neoplex.core.ambush.ShipBounties;
import dev.neoplex.core.economy.Economies;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AMBUSH's ship bounties pay Plex and say so. See {@link ShipBounties}. */
@Pseudo
@Mixin(targets = "com.tiyunsol.ambush.EncounterJourneys", remap = false)
public abstract class AmbushBountyMixin {
    @WrapOperation(method = "offer", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"))
    private static MutableComponent neoplex$noticeReward(String key, Object[] args, Operation<MutableComponent> original) {
        if (ShipBounties.active() && args.length == 1 && args[0] instanceof Integer points)
            return Component.literal("Reward: " + Economies.fmt(ShipBounties.reward(points)));
        return original.call(key, args);
    }

    @ModifyArg(method = {"guideStack", "tell"}, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"))
    private static String neoplex$words(String text) {
        return ShipBounties.inPlex(text);
    }

    @Inject(method = "acceptBounty", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$dailyLimit(ServerPlayer player, ItemStack notice, CallbackInfoReturnable<ItemStack> cir) {
        if (!ShipBounties.mayStart(player)) cir.setReturnValue(ItemStack.EMPTY);
    }

    @Inject(method = "acceptBounty", at = @At("RETURN"), require = 0)
    private void neoplex$started(ServerPlayer player, ItemStack notice, CallbackInfoReturnable<ItemStack> cir) {
        if (!cir.getReturnValue().isEmpty()) ShipBounties.started(player);
    }

    @WrapOperation(method = "closeBounty", require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/player/Inventory;placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;)V"))
    private void neoplex$reward(Inventory inventory, ItemStack emeralds, Operation<Void> original) {
        if (!(inventory.player instanceof ServerPlayer p) || !ShipBounties.pay(p, emeralds)) original.call(inventory, emeralds);
    }

    @WrapOperation(method = "closeBounty", require = 0, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/entity/player/Inventory;placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;)V"))
    private void neoplex$refund(Inventory inventory, ItemStack notice, Operation<Void> original) {
        original.call(inventory, notice);
        if (inventory.player instanceof ServerPlayer p) ShipBounties.returned(p);
    }
}

package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.ithundxr.createnumismatics.content.backend.Coin;
import dev.ithundxr.createnumismatics.content.backend.ReasonHolder;
import dev.ithundxr.createnumismatics.content.backend.behaviours.SliderStylePriceBehaviour;
import dev.ithundxr.createnumismatics.content.coins.CoinItem;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Purse;
import dev.neoplex.core.economy.Statement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Player shops (vendors, and anything else priced with Numismatics' coin sliders) are paid by value from the purse
 * and loose coins, with change going back into the purse. Both sides get a line in their money log.
 */
@Mixin(value = SliderStylePriceBehaviour.class, remap = false)
public abstract class NumismaticsVendorMixin {
    @Shadow private int totalPrice;
    @Unique private long neoplex$paid;

    @Redirect(method = "deduct(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;ZLdev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Z",
            require = 0, at = @At(value = "INVOKE",
            target = "Ldev/ithundxr/createnumismatics/content/coins/CoinItem;extract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Ljava/util/Map;Z)Z"))
    private boolean neoplex$payFromPurse(Player player, InteractionHand hand, Map<Coin, Integer> prices, boolean simulate) {
        long total = 0;
        for (var e : prices.entrySet()) total += (long) e.getKey().toSpurs(e.getValue());
        if (!dev.neoplex.core.Gate.on || !Purse.enabled() || !(player instanceof ServerPlayer p)) {
            boolean ok = CoinItem.extract(player, hand, prices, simulate);
            if (ok && !simulate && dev.neoplex.core.Gate.on && player instanceof ServerPlayer sp && total > 0)
                Statement.add(sp.server, sp.getUUID(), Statement.Kind.SHOP, total);
            return ok;
        }
        if (total <= 0) return true;
        var eco = Economies.get();
        if (eco.carried(p) < total) return false;
        if (simulate) return true;
        long taken = eco.takeCarried(p, total);
        if (taken < total) { Purse.addValue(p, taken); Purse.sync(p); return false; } // never half pays
        Statement.add(p.server, p.getUUID(), Statement.Kind.SHOP, taken);
        return true;
    }

    /** The coins went into the shop: its owner earned them. */
    @Inject(method = "deduct(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;ZLdev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Z",
            at = @At("RETURN"), require = 0)
    private void neoplex$logSale(Player player, InteractionHand hand, boolean keep, ReasonHolder reason, CallbackInfoReturnable<Boolean> cir) {
        if (keep && cir.getReturnValueZ() && player instanceof ServerPlayer p) neoplex$owner(p, Statement.Kind.SHOP_SALE, totalPrice);
    }

    @Inject(method = "pay(Lnet/minecraft/world/entity/player/Player;)V", at = @At("HEAD"), require = 0)
    private void neoplex$startPay(Player player, CallbackInfo ci) {
        neoplex$paid = 0;
    }

    @WrapOperation(method = "pay(Lnet/minecraft/world/entity/player/Player;)V", require = 0,
            at = @At(value = "INVOKE",
                    target = "Ldev/ithundxr/createnumismatics/util/ItemUtil;givePlayerItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)V"))
    private void neoplex$trackPay(Player player, ItemStack stack, Operation<Void> original) {
        if (stack.getItem() instanceof CoinItem coin && stack.getCount() > 0)
            neoplex$paid += (long) coin.coin.toSpurs(stack.getCount());
        original.call(player, stack);
    }

    /** A shop that buys: the coins come out of it. Only logs coins actually given to the player. */
    @Inject(method = "pay(Lnet/minecraft/world/entity/player/Player;)V", at = @At("RETURN"), require = 0)
    private void neoplex$logPay(Player player, CallbackInfo ci) {
        long paid = neoplex$paid;
        neoplex$paid = 0;
        if (paid <= 0 || !dev.neoplex.core.compat.NumismaticsShopCardsOff.off() || !(player instanceof ServerPlayer p)) return;
        Statement.add(p.server, p.getUUID(), Statement.Kind.SHOP_SALE, paid);
        neoplex$owner(p, Statement.Kind.SHOP, paid);
    }

    private void neoplex$owner(ServerPlayer p, Statement.Kind kind, long amount) {
        if (!dev.neoplex.core.compat.NumismaticsShopCardsOff.off()) return;
        Object be = ((BlockEntityBehaviour) (Object) this).blockEntity;
        if (!(be instanceof NumismaticsShopOwnerAccess shop) || shop.neoplex$owner() == null) return;
        if (BuiltInRegistries.BLOCK.getKey(((BlockEntity) be).getBlockState().getBlock()).getPath().startsWith("creative")) return; // never runs dry, so nobody pays
        Statement.add(p.server, shop.neoplex$owner(), kind, amount);
    }
}

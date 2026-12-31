package dev.neoplex.core.mixin;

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
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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

    @Redirect(method = "deduct(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;ZLdev/ithundxr/createnumismatics/content/backend/ReasonHolder;)Z",
            require = 0, at = @At(value = "INVOKE",
            target = "Ldev/ithundxr/createnumismatics/content/coins/CoinItem;extract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Ljava/util/Map;Z)Z"))
    private boolean neoplex$payFromPurse(Player player, InteractionHand hand, Map<Coin, Integer> prices, boolean simulate) {
        if (!dev.neoplex.core.Gate.on || !Purse.enabled() || !(player instanceof ServerPlayer p))
            return CoinItem.extract(player, hand, prices, simulate);
        long total = 0;
        for (var e : prices.entrySet()) total += (long) e.getKey().toSpurs(e.getValue());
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
        if (keep && cir.getReturnValueZ() && player instanceof ServerPlayer p) neoplex$owner(p, Statement.Kind.SHOP_SALE);
    }

    /** A shop that buys: the coins come out of it. */
    @Inject(method = "pay(Lnet/minecraft/world/entity/player/Player;)V", at = @At("RETURN"), require = 0)
    private void neoplex$logPay(Player player, CallbackInfo ci) {
        if (!dev.neoplex.core.compat.NumismaticsShopCardsOff.off() || !(player instanceof ServerPlayer p)) return;
        Statement.add(p.server, p.getUUID(), Statement.Kind.SHOP_SALE, totalPrice);
        neoplex$owner(p, Statement.Kind.SHOP);
    }

    private void neoplex$owner(ServerPlayer p, Statement.Kind kind) {
        if (!dev.neoplex.core.compat.NumismaticsShopCardsOff.off()) return;
        Object be = ((BlockEntityBehaviour) (Object) this).blockEntity;
        if (!(be instanceof NumismaticsShopOwnerAccess shop) || shop.neoplex$owner() == null) return;
        if (BuiltInRegistries.BLOCK.getKey(((BlockEntity) be).getBlockState().getBlock()).getPath().startsWith("creative")) return; // never runs dry, so nobody pays
        Statement.add(p.server, shop.neoplex$owner(), kind, totalPrice);
    }
}

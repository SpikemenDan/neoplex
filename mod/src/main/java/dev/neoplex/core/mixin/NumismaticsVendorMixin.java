package dev.neoplex.core.mixin;

import dev.ithundxr.createnumismatics.content.backend.Coin;
import dev.ithundxr.createnumismatics.content.backend.behaviours.SliderStylePriceBehaviour;
import dev.ithundxr.createnumismatics.content.coins.CoinItem;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Purse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;

/**
 * Player shops (vendors, and anything else priced with Numismatics' coin sliders) are paid by value from the purse
 * and loose coins, with change going back into the purse. Card payments are untouched.
 */
@Mixin(value = SliderStylePriceBehaviour.class, remap = false)
public abstract class NumismaticsVendorMixin {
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
        dev.neoplex.core.economy.Statement.add(p.server, p.getUUID(), dev.neoplex.core.economy.Statement.Kind.SHOP, taken);
        return true;
    }
}

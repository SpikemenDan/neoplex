package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.p3pp3rf1y.sophisticatedbackpacks.upgrades.anvil.AnvilUpgradeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Same cap removal inside Sophisticated Backpacks' portable anvil tab. See {@link AnvilPriceMixin}. */
@Mixin(AnvilUpgradeTab.class)
public abstract class BackpackAnvilTabMixin {
    @ModifyExpressionValue(method = "renderCost", at = @At(value = "CONSTANT", args = "intValue=40"))
    private int neoplex$neverTooExpensive(int limit) {
        return Integer.MAX_VALUE;
    }
}

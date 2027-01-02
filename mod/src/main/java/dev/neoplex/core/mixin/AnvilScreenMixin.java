package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A price of 40 levels or more shows as a price instead of "Too Expensive!". See {@link AnvilPriceMixin}. */
@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin {
    @ModifyExpressionValue(method = "renderLabels", at = @At(value = "CONSTANT", args = "intValue=40"))
    private int neoplex$neverTooExpensive(int limit) {
        return Integer.MAX_VALUE;
    }
}

package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.world.RecruitsHireTrade;
import dev.neoplex.core.client.recruits.NobleLayout;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the noble's offers like a villager's trades. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.NobleTradeScreen$TradeList$TradeEntry")
public abstract class NobleTradeEntryMixin {
    @Shadow @Final private RecruitsHireTrade trade;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void neoplex$trade(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float delta, CallbackInfo ci) {
        NobleLayout.row(g, trade, left, top, width, height, mouseX, mouseY, hovered);
        ci.cancel();
    }
}

package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.world.RecruitsHireTrade;
import dev.neoplex.core.client.recruits.RecruitPrices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Writes the Plex value under the name of each of the noble's offers. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.NobleTradeScreen$TradeList$TradeEntry")
public abstract class NobleTradeEntryMixin {
    @Shadow @Final private RecruitsHireTrade trade;

    @Inject(method = "render", at = @At("RETURN"))
    private void neoplex$price(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float delta, CallbackInfo ci) {
        String worth = RecruitPrices.worth(trade.cost);
        if (worth == null) return;
        g.drawString(Minecraft.getInstance().font, worth, left + 4, top + 13, 0xFFFFFFFF, false);
        // The list clips what it draws, so the coin's tooltip is left to the screen.
        int x = left + 54, y = top + 18;
        if (hovered && mouseX >= x && mouseY >= y && mouseX < x + 16 && mouseY < y + 16) RecruitPrices.tooltipLater(trade.cost);
    }
}

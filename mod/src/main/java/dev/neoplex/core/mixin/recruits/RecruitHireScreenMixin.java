package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.client.gui.RecruitHireScreen;
import com.talhanation.recruits.entities.AbstractRecruitEntity;
import dev.neoplex.core.client.recruits.RecruitPrices;
import dev.neoplex.core.client.recruits.RecruitsLook;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Says what hiring this recruit costs in Plex, above the hire button. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.RecruitHireScreen")
public abstract class RecruitHireScreenMixin extends Screen {
    @Shadow private AbstractRecruitEntity recruit;

    private RecruitHireScreenMixin() { super(Component.empty()); }

    @Inject(method = "renderLabels", at = @At("RETURN"))
    private void neoplex$price(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
        String worth = RecruitPrices.worth(recruit.getCost());
        if (worth == null) return;
        g.drawString(font, "Price", 8, 90, RecruitsLook.DIM, false);
        g.drawString(font, worth, 8 + font.width("Price "), 90, 0xFFFFFFFF, false);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void neoplex$coin(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        RecruitHireScreen self = (RecruitHireScreen) (Object) this;
        RecruitPrices.tooltip(g, recruit.getCost(), self.getGuiLeft() + 70, self.getGuiTop() + 101, mouseX, mouseY);
    }
}

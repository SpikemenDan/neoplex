package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.client.gui.RecruitInventoryScreen;
import com.talhanation.recruits.client.gui.widgets.ScrollDropDownMenu;
import dev.neoplex.core.client.recruits.RecruitLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts one recruit's screen on a single panel; RecruitLayout does the work. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.RecruitInventoryScreen")
public abstract class RecruitInventoryScreenMixin extends Screen {
    @Shadow private ScrollDropDownMenu<?> groupSelectionDropDownMenu;

    private RecruitInventoryScreenMixin() { super(Component.empty()); }

    @Inject(method = "init", at = @At("RETURN"))
    private void neoplex$layout(CallbackInfo ci) { RecruitLayout.apply(neoplex$self()); }

    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true)
    private void neoplex$panel(GuiGraphics g, float delta, int mouseX, int mouseY, CallbackInfo ci) {
        RecruitLayout.draw(g, neoplex$self(), groupSelectionDropDownMenu, mouseX, mouseY);
        ci.cancel();
    }

    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void neoplex$labels(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) { ci.cancel(); }

    /** The panel is wider than the mod's, so a held item must not be thrown when its sides are clicked. */
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        Rect2i p = RecruitLayout.panel(neoplex$self());
        return mouseX < p.getX() || mouseY < p.getY() || mouseX >= p.getX() + p.getWidth() || mouseY >= p.getY() + p.getHeight();
    }

    private RecruitInventoryScreen neoplex$self() { return (RecruitInventoryScreen) (Object) this; }
}

package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.client.gui.RecruitHireScreen;
import com.talhanation.recruits.client.gui.widgets.ScrollDropDownMenu;
import com.talhanation.recruits.entities.AbstractRecruitEntity;
import com.talhanation.recruits.inventory.RecruitHireMenu;
import dev.neoplex.core.client.recruits.HireLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.gui.widget.ExtendedButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the hire screen room for the recruit and its price; HireLayout does the work. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.RecruitHireScreen")
public abstract class RecruitHireScreenMixin extends AbstractContainerScreen<RecruitHireMenu> {
    @Shadow private AbstractRecruitEntity recruit;
    @Shadow private ExtendedButton hireButton;
    @Shadow private ScrollDropDownMenu<?> groupSelectionDropDownMenu;

    private RecruitHireScreenMixin() { super(null, null, Component.empty()); }

    @Inject(method = "init", at = @At("RETURN"))
    private void neoplex$layout(CallbackInfo ci) {
        leftPos += HireLayout.LEFT / 2;
        HireLayout.apply(neoplex$self(), hireButton, groupSelectionDropDownMenu);
    }

    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true)
    private void neoplex$panel(GuiGraphics g, float delta, int mouseX, int mouseY, CallbackInfo ci) {
        HireLayout.draw(g, neoplex$self(), recruit, hireButton, mouseX, mouseY);
        ci.cancel();
    }

    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void neoplex$labels(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) { ci.cancel(); }

    @Inject(method = "render", at = @At("RETURN"))
    private void neoplex$coin(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        HireLayout.tooltip(g, neoplex$self(), recruit, mouseX, mouseY);
    }

    /** The panel is wider than the mod's, so a held item must not be thrown when its left part is clicked. */
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        Rect2i p = HireLayout.panel(neoplex$self());
        return mouseX < p.getX() || mouseY < p.getY() || mouseX >= p.getX() + p.getWidth() || mouseY >= p.getY() + p.getHeight();
    }

    private RecruitHireScreen neoplex$self() { return (RecruitHireScreen) (Object) this; }
}

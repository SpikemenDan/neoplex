package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.client.gui.CommandScreen;
import com.talhanation.recruits.client.gui.group.RecruitsGroupButton;
import dev.neoplex.core.client.recruits.CommandLayout;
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

import java.util.List;

@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.CommandScreen")
public abstract class CommandScreenMixin extends Screen {
    @Shadow private List<RecruitsGroupButton> groupButtons;

    private CommandScreenMixin() { super(Component.empty()); }

    @Inject(method = "setButtons", at = @At("RETURN"))
    private void neoplex$layout(CallbackInfo ci) { CommandLayout.apply((CommandScreen) (Object) this); }

    @Inject(method = "renderBackground", at = @At("RETURN"))
    private void neoplex$backdrop(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        int x = width / 2 - 202, y = height / 2 - 120;
        g.fill(x, y, x + 404, y + 211, 0xE81A1B20);
        g.renderOutline(x, y, 404, 211, RecruitsLook.EDGE);
        g.fill(width / 2 - 194, height / 2 - 40, width / 2 + 194, height / 2 - 39, 0x22FFFFFF);
        CommandLayout.draw(g);
    }

    /** The mod writes its two tips in dark grey over the world; ours are light and centred under the buttons. */
    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void neoplex$tips(GuiGraphics g, int mx, int my, CallbackInfo ci) {
        g.pose().pushPose();
        CommandScreen self = (CommandScreen) (Object) this;
        g.pose().translate(-self.getGuiLeft(), -self.getGuiTop(), 0);
        if (groupButtons == null || groupButtons.isEmpty())
            g.drawString(font, "Recruits must be nearby, listening and in a group to take orders.", width / 2 - 194, height / 2 - 93, RecruitsLook.DIM, true);
        g.drawCenteredString(font, "Right Click: Select All Groups · Mouse Wheel: Switch Tabs", width / 2, height / 2 + 96, RecruitsLook.DIM);
        g.pose().popPose();
        ci.cancel();
    }
}

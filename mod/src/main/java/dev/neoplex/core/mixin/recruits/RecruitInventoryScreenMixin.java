package dev.neoplex.core.mixin.recruits;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Makes the order buttons beside a recruit's inventory wide enough for their text, with the same gap on both sides. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.RecruitInventoryScreen")
public abstract class RecruitInventoryScreenMixin extends Screen {
    private RecruitInventoryScreenMixin() { super(Component.empty()); }

    @Inject(method = "init", at = @At("RETURN"))
    private void neoplex$widen(CallbackInfo ci) {
        int panel = 176, gap = 6, room = (width - panel) / 2 - gap - 2, w = Math.min(108, Math.max(80, room));
        for (GuiEventListener child : children()) {
            if (!(child instanceof AbstractWidget b) || b.getWidth() != 80 || b.getHeight() != 20) continue;
            b.setX(b.getX() < width / 2 ? (width - panel) / 2 - gap - w : (width + panel) / 2 + gap);
            b.setWidth(w);
        }
    }
}

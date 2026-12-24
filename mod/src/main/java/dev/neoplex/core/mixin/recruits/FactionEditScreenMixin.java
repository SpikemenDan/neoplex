package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.client.ClientManager;
import dev.neoplex.core.client.recruits.RecruitPrices;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the Plex value on the Create Faction button. Saving changes only has room for the coin and its tooltip. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.faction.FactionEditScreen")
public abstract class FactionEditScreenMixin extends Screen {
    @Shadow private int totalCost;
    @Shadow private Button saveButton;
    @Shadow private int guiTop;
    @Unique private Button neoplex$priced;

    private FactionEditScreenMixin() { super(Component.empty()); }

    @Inject(method = "renderForeground", at = @At("RETURN"))
    private void neoplex$price(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        boolean create = ClientManager.ownFaction == null;
        String worth = RecruitPrices.worth(totalCost);
        if (create && worth != null && saveButton != null && neoplex$priced != saveButton) {
            saveButton.setMessage(saveButton.getMessage().copy().append(" · " + worth + "    ")); // the spaces keep it off the coin
            neoplex$priced = saveButton;
        }
        // While the button is off, Recruits' own list of what's missing shows there instead.
        if (saveButton != null && saveButton.active) RecruitPrices.tooltip(g, totalCost, width / 2 + (create ? 63 : -28), guiTop + 140, mouseX, mouseY);
    }
}

package dev.neoplex.fixes.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.RewardButton;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.neoplex.fixes.client.QuestRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A claimed reward fades instead of getting its own checkmark next to the task's. */
@Mixin(value = RewardButton.class, remap = false)
public abstract class RewardButtonMixin {
    @Shadow @Final Reward reward;

    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftblibrary/icon/Icon;draw(Lnet/minecraft/client/gui/GuiGraphics;IIII)V", ordinal = 0))
    private void neoplex$noCheck(Icon check, GuiGraphics graphics, int x, int y, int w, int h, Operation<Void> original) {
    }

    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/client/gui/quests/RewardButton;drawIcon(Lnet/minecraft/client/gui/GuiGraphics;Ldev/ftb/mods/ftblibrary/ui/Theme;IIII)V"))
    private void neoplex$fade(RewardButton self, GuiGraphics graphics, Theme theme, int x, int y, int w, int h, Operation<Void> original) {
        original.call(self, graphics, theme, x, y, w, h);
        var team = ClientQuestFile.INSTANCE.selfTeamData;
        if (team != null && team.getClaimType(Minecraft.getInstance().player.getUUID(), reward).isClaimed()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0F, 0F, 190F);  // above the item, below its count
            graphics.fill(x, y, x + w, y + h, 0xB41C2233);  // the window's own color
            graphics.pose().popPose();
        }
    }

    @Inject(method = "onClicked", at = @At("HEAD"), cancellable = true)
    private void neoplex$showRecipe(MouseButton button, CallbackInfo ci) {
        if (QuestRecipes.wants(button)) {
            QuestRecipes.show((Widget) (Object) this);
            ci.cancel();
        }
    }
}

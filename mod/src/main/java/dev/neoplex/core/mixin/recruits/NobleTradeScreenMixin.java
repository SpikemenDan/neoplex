package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.client.gui.component.RecruitsMultiLineEditBox;
import com.talhanation.recruits.client.gui.RecruitsScreenBase;
import com.talhanation.recruits.client.gui.widgets.ScrollDropDownMenu;
import com.talhanation.recruits.entities.VillagerNobleEntity;
import com.talhanation.recruits.world.RecruitsHireTrade;
import dev.neoplex.core.client.recruits.NobleLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Comparator;
import java.util.List;

/** Gives the noble's screen a wider panel with its offers drawn as trades; NobleLayout does the work. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.NobleTradeScreen")
public abstract class NobleTradeScreenMixin extends RecruitsScreenBase {
    @Shadow @Final private VillagerNobleEntity villagerNoble;
    @Shadow private RecruitsHireTrade selection;
    @Shadow private Button hireButton;
    @Shadow private List<Villager> villagerList;
    @Shadow private RecruitsMultiLineEditBox descriptionBox;
    @Shadow private ScrollDropDownMenu<?> groupSelectionDropDownMenu;
    @Unique private ObjectSelectionList<?> neoplex$offers;

    private NobleTradeScreenMixin() { super(Component.empty(), 0, 0); }

    @Inject(method = "init", at = @At("HEAD"))
    private void neoplex$size(CallbackInfo ci) {
        xSize = NobleLayout.width(width);
        ySize = NobleLayout.height();
    }

    @ModifyConstant(method = "init", constant = @Constant(intValue = 40))
    private int neoplex$rowHeight(int old) { return NobleLayout.ROW; }

    @Inject(method = "init", at = @At("RETURN"))
    private void neoplex$layout(CallbackInfo ci) {
        AbstractWidget inventory = null;
        for (GuiEventListener child : children()) {
            if (child instanceof ObjectSelectionList<?> list) neoplex$offers = list;
            else if (child instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().endsWith(".openInventory")) inventory = b;
        }
        NobleLayout.apply(guiLeft, guiTop, xSize, neoplex$offers, hireButton, groupSelectionDropDownMenu, inventory);
        removeWidget(descriptionBox); // one short line on the panel instead of the long text
    }

    /** Cheapest first. The mod lists offers in the order the noble learned them; ones that cost the same keep it. */
    @Inject(method = "copyTrades", at = @At("RETURN"))
    private void neoplex$byPrice(List<RecruitsHireTrade> original, CallbackInfoReturnable<List<RecruitsHireTrade>> ci) {
        ci.getReturnValue().sort(Comparator.comparingInt(offer -> offer.cost));
    }

    /** Picks the first offer, so the right side isn't empty when the screen opens. */
    @Inject(method = "loadTrades", at = @At("RETURN"))
    private void neoplex$first(CallbackInfo ci) {
        if (selection == null && neoplex$offers != null && !neoplex$offers.children().isEmpty())
            neoplex$offers.children().get(0).mouseClicked(0, 0, 0);
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void neoplex$panel(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        NobleLayout.draw(g, villagerNoble, selection, villagerList == null ? 0 : villagerList.size(), hireButton, guiLeft, guiTop, xSize, mouseX, mouseY);
        ci.cancel();
    }

    @Inject(method = "renderForeground", at = @At("HEAD"), cancellable = true)
    private void neoplex$labels(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) { ci.cancel(); }

    @Inject(method = "onClose", at = @At("RETURN"))
    private void neoplex$close(CallbackInfo ci) { NobleLayout.close(); }
}

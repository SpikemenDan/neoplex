package dev.neoplex.core.mixin.recruits;

import com.talhanation.recruits.world.RecruitsGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Shrinks a long group name so it stays on its button. */
@Pseudo
@Mixin(targets = "com.talhanation.recruits.client.gui.group.RecruitsGroupButton")
public abstract class GroupButtonMixin extends Button {
    @Shadow private RecruitsGroup group;

    private GroupButtonMixin() { super(0, 0, 0, 0, Component.empty(), b -> {}, DEFAULT_NARRATION); }

    @ModifyConstant(method = "renderWidget", constant = @Constant(floatValue = 0.65F))
    private float neoplex$scale(float old) {
        return Math.min(old, (getWidth() - 4F) / Math.max(1, Minecraft.getInstance().font.width(group.getName())));
    }
}

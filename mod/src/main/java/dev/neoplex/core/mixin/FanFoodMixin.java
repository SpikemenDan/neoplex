package dev.neoplex.core.mixin;

import dev.neoplex.core.Config;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** All food is handmade: Create's bulk smoking and blasting (encased fans) won't cook food. Skipped without Create. */
@Pseudo
@Mixin(targets = {
        "com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes$SmokingType",
        "com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes$BlastingType"}, remap = false)
public abstract class FanFoodMixin {
    @Inject(method = "canProcess", at = @At("HEAD"), cancellable = true, require = 0)
    private void neoplex$noFoodFans(ItemStack stack, Level level, CallbackInfoReturnable<Boolean> cir) {
        if (Config.HANDMADE_FOOD.get() && Config.HANDMADE_NO_FAN_COOKING.get() && stack.has(DataComponents.FOOD)) cir.setReturnValue(false);
    }
}

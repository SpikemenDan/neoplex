package dev.neoplex.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.neoplex.core.rules.AnvilPrice;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Anvil prices don't climb with use and nothing is too expensive ({@link AnvilPrice}). What an anvil can do stays
 * vanilla's own code, so other mods' anvil recipes keep working.
 */
@Mixin(AnvilMenu.class)
public abstract class AnvilPriceMixin extends ItemCombinerMenu {
    @Shadow @Final private DataSlot cost;
    @Shadow public int repairItemCountCost;

    private AnvilPriceMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access) {
        super(type, id, inventory, access);
    }

    /** Earlier anvil uses count for nothing, including on existing gear. */
    @WrapOperation(method = "createResult", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getOrDefault(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object neoplex$noEarlierUses(ItemStack stack, DataComponentType<?> type, Object none, Operation<Object> original) {
        return type == DataComponents.REPAIR_COST ? none : original.call(stack, type, none);
    }

    @Inject(method = "calculateIncreasedRepairCost", at = @At("HEAD"), cancellable = true)
    private static void neoplex$noIncrease(int uses, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(uses);
    }

    /** Replace vanilla's price right after it is set. */
    @Inject(method = "createResult", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/DataSlot;set(I)V", ordinal = 0, shift = At.Shift.AFTER),
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(JJJ)J")))
    private void neoplex$price(CallbackInfo ci, @Local(ordinal = 0) ItemStack before, @Local(ordinal = 1) ItemStack after,
                               @Local ItemEnchantments.Mutable enchantments, @Local(ordinal = 0) LocalIntRef charged, @Local(ordinal = 1) int renamed) {
        if (after.isEmpty()) return;
        int enchanting = 0;
        var had = EnchantmentHelper.getEnchantmentsForCrafting(before);
        for (var holder : enchantments.keySet()) {
            int level = enchantments.getLevel(holder);
            if (level > had.getLevel(holder)) enchanting += AnvilPrice.enchant(holder.value().getAnvilCost(), level);
        }
        int price = AnvilPrice.repair(after.getDamageValue() < before.getDamageValue(), repairItemCountCost)
                + enchanting + (renamed > 0 ? AnvilPrice.RENAME : 0);
        // One book for a whole stack: keep vanilla's refusal.
        if (enchanting > 0 && before.getCount() > 1 && !player.getAbilities().instabuild) price = 0;
        cost.set(price);
        charged.set(price);
    }

    @ModifyExpressionValue(method = "createResult", at = @At(value = "CONSTANT", args = "intValue=40"),
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(JJJ)J")))
    private int neoplex$neverTooExpensive(int limit) {
        return Integer.MAX_VALUE;
    }
}

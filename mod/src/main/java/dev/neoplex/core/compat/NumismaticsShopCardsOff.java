package dev.neoplex.core.compat;

import dev.ithundxr.createnumismatics.registry.NumismaticsTags;
import net.minecraft.world.item.ItemStack;

/** Shared check for the bank-cards-off mixins (not a mixin itself). */
public final class NumismaticsShopCardsOff {
    public static boolean off() { return dev.neoplex.core.Gate.on && dev.neoplex.core.economy.Purse.enabled(); }

    public static boolean isCard(ItemStack s) {
        return NumismaticsTags.AllItemTags.CARDS.matches(s) || NumismaticsTags.AllItemTags.AUTHORIZED_CARDS.matches(s);
    }

    /** Set while a salepoint purchase looks up the buyer's card: salepoints are the one place cards still pay. */
    public static final ThreadLocal<Boolean> EXEMPT = ThreadLocal.withInitial(() -> false);

    public static boolean exempt() { return EXEMPT.get(); }

    private NumismaticsShopCardsOff() {}
}

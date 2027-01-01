package dev.neoplex.core;

import dev.neoplex.core.rules.AnvilPrice;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnvilPriceTest {
    @Test
    void repairChargesPerMaterialOrFlatMerge() {
        assertEquals(0, AnvilPrice.repair(false, 0));
        assertEquals(AnvilPrice.MERGE, AnvilPrice.repair(true, 0));
        assertEquals(6, AnvilPrice.repair(true, 3));
        assertEquals(2, AnvilPrice.repair(false, 1));
    }

    @Test
    void enchantScalesByRarityAndLevel() {
        assertEquals(2, AnvilPrice.enchant(1, 1));   // Sharpness I
        assertEquals(10, AnvilPrice.enchant(1, 5));  // Sharpness V
        assertEquals(6, AnvilPrice.enchant(2, 3));   // Fortune/Looting III
        assertEquals(4, AnvilPrice.enchant(4, 1));   // Mending / Silk Touch I
        assertEquals(12, AnvilPrice.enchant(4, 3));  // Thorns III
    }
}

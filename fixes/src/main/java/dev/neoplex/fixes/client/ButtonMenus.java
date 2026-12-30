package dev.neoplex.fixes.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

/**
 * Neoplex Core draws its markets, banks, trades and warrants in a plain chest screen, where a click on an item buys it,
 * pays or accepts. Mods that click through a chest on their own have to stay out of those. The title is all a player's
 * game gets to know about them, so a new screen like that in Core needs its title here.
 */
public final class ButtonMenus {
    private static final String[] STARTS = {"Government market: ", "Government bank: ", "Farmer's market: ", "Trade: you | ", "ATM: ", "Search: ", "Seize: "};

    private ButtonMenus() {
    }

    public static boolean is(Screen screen) {
        if (!(screen instanceof ContainerScreen)) {
            return false;
        }
        String title = screen.getTitle().getString();
        for (String start : STARTS) {
            if (title.startsWith(start)) {
                return true;
            }
        }
        return title.equals("Economy") || title.equals("Bank");
    }
}

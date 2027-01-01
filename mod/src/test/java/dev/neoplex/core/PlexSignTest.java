package dev.neoplex.core;

import dev.neoplex.core.rules.PlexSign;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlexSignTest {
    @Test
    void formatsWholeAndNegativeAmounts() {
        assertEquals(PlexSign.SIGN + "1,234", PlexSign.of(1234));
        assertEquals("-" + PlexSign.SIGN + "47", PlexSign.of(-47));
        assertEquals(PlexSign.SIGN + "0", PlexSign.of(0));
    }

    @Test
    void replacesPriceStringsOnly() {
        assertEquals("64 for " + PlexSign.SIGN + "16", PlexSign.in("64 for 16 Plex"));
        assertEquals(PlexSign.SIGN + "0.25", PlexSign.in("0.25 Plex"));
        assertEquals("Pay " + PlexSign.SIGN + "{}?", PlexSign.in("Pay {} Plex?"));
        assertEquals("10 Coins", PlexSign.in("10 Coins"));
    }

    @Test
    void keepsWordOnBalancesAndSupportsSpoken() {
        assertEquals("-" + PlexSign.SIGN + "47 Plex", PlexSign.balance("-47 Plex"));
        assertEquals(PlexSign.SIGN + "1,234 Plex", PlexSign.balance("1,234 Plex"));
        assertEquals("1,234 Plex", PlexSign.spoken(PlexSign.SIGN + "1,234 Plex"));
        assertEquals("16 Plex", PlexSign.spoken(PlexSign.SIGN + "16"));
    }
}

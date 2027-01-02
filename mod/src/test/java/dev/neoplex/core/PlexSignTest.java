package dev.neoplex.core;

import dev.neoplex.core.rules.PlexSign;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlexSignTest {
    @Test
    void formatsWholeAndNegativeAmounts() {
        assertEquals("1,234" + PlexSign.SIGN, PlexSign.of(1234));
        assertEquals("-47" + PlexSign.SIGN, PlexSign.of(-47));
        assertEquals("0" + PlexSign.SIGN, PlexSign.of(0));
    }

    @Test
    void replacesPriceStringsOnly() {
        assertEquals("64 for 16" + PlexSign.SIGN, PlexSign.in("64 for 16 Plex"));
        assertEquals("0.25" + PlexSign.SIGN, PlexSign.in("0.25 Plex"));
        assertEquals("Pay {}" + PlexSign.SIGN + "?", PlexSign.in("Pay {} Plex?"));
        assertEquals("10 Coins", PlexSign.in("10 Coins"));
    }

    @Test
    void formatsBalancesTooltipsAndSpoken() {
        assertEquals("-47" + PlexSign.SIGN, PlexSign.balance("-47 Plex"));
        assertEquals("1,234" + PlexSign.SIGN, PlexSign.balance("1,234 Plex"));
        assertEquals("16" + PlexSign.SIGN + " (Plex)", PlexSign.labeled("16 Plex"));
        assertEquals("10 Coins", PlexSign.labeled("10 Coins"));
        assertEquals("1,234 Plex", PlexSign.spoken("1,234" + PlexSign.SIGN));
        assertEquals("-47 Plex", PlexSign.spoken("-47" + PlexSign.SIGN));
        assertEquals("16 Plex", PlexSign.spoken("16" + PlexSign.SIGN + " (Plex)"));
        assertEquals("1,234 Plex", PlexSign.spoken("1,234" + PlexSign.SIGN + " Plex"));
    }
}

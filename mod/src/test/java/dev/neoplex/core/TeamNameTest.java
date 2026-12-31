package dev.neoplex.core;

import dev.neoplex.core.rules.TeamName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TeamNameTest {
    @Test
    void ordinaryNamesAreFine() {
        for (String s : new String[] {"Builders", "Alex's Team", "The 3rd Floor", "Café Été", "Go Vikings!", "Gove Street", "R&D (Night Shift)", "007"}) assertNull(TeamName.problem(s), s);
    }

    @Test
    void nothingPassesForTheGovernment() {
        for (String s : new String[] {"The Government", "G0vernment", "GOVERNMENT LAND", "g o v e r n m e n t", "Góvernment", "G\u00f8v3rnment", "6overnment", "Goverment", "Gov", "The Gov", "Govt Land", "gov't"})
            assertNotNull(TeamName.problem(s), s);
        assertNotNull(TeamName.problem("G\u043evernment")); // a Cyrillic o
        assertNotNull(TeamName.problem("\u0262\u1d0f\u1d20")); // small capitals
    }

    @Test
    void namesCantBreakTheMenuOrCarryColors() {
        assertEquals("Red Team", TeamName.clean("  \u00a7cRed\u00a7r \t Team\n"));
        for (String s : new String[] {"a|b", "a\u001Fb", "a;b=c", "a{}b", "", "   ", "!!!", "x".repeat(25)}) assertNotNull(TeamName.problem(TeamName.clean(s)), s);
    }

    @Test
    void namesSetSomewhereElseAreMadeSafeToo() {
        assertEquals("Builders", TeamName.shown("Builders", "Alex's Team"));
        assertEquals("Alex's Team", TeamName.shown("The Government", "Alex's Team"));
        assertEquals("Alex's Team", TeamName.shown("", "Alex's Team"));
        assertEquals("a".repeat(24), TeamName.shown("a".repeat(45), "Alex's Team"));
        assertTrue(TeamName.same("B0b's Team", "bobs  team"));
        assertFalse(TeamName.same("Bob's Team", "Rob's Team"));
    }
}

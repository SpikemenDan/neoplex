package dev.neoplex.core;

import dev.neoplex.core.rules.LandLevel;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.neoplex.core.rules.LandLevel.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LandLevelTest {
    @Test
    void whoeverCanBuildCanDoTheRest() {
        assertEquals(TEAM, ONLY_ME.with(TEAM));
        assertEquals(EVERYONE, EVERYONE.with(TEAM));
        assertEquals(List.of(TEAM, FRIENDS, EVERYONE), LandLevel.from(TEAM));
        assertEquals(List.of(EVERYONE), LandLevel.from(EVERYONE));
        assertEquals(FRIENDS, LandLevel.byWord("friends"));
    }

    @Test
    void governmentLandHasNoTeamAndIsNeverOpenToBuildOn() {
        assertEquals(List.of(ONLY_ME, FRIENDS), LandLevel.forGovernment(true, ONLY_ME));
        assertEquals(List.of(ONLY_ME, FRIENDS, EVERYONE), LandLevel.forGovernment(false, ONLY_ME));
        assertEquals(List.of(FRIENDS, EVERYONE), LandLevel.forGovernment(false, FRIENDS));
    }
}

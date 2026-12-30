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
}

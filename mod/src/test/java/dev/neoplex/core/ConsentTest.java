package dev.neoplex.core;

import dev.neoplex.core.rules.Consent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConsentTest {
    @Test
    void nobodyToAskMeansGoAhead() {
        assertEquals(Set.of(), Consent.missing(List.<String>of(), o -> false));
    }

    @Test
    void everyOwnerHasToAgree() {
        assertEquals(Set.of("Bob"), Consent.missing(List.of("Alice", "Bob"), "Alice"::equals));
        assertEquals(Set.of("Alice", "Bob"), Consent.missing(List.of("Alice", "Bob"), o -> false));
        assertEquals(Set.of(), Consent.missing(List.of("Alice", "Bob"), o -> true));
    }
}

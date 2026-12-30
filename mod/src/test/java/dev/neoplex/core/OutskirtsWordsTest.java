package dev.neoplex.core;

import dev.neoplex.core.rules.OutskirtsWords;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OutskirtsWordsTest {
    @Test
    void namesWhoseTheyAre() {
        assertEquals("Alex's Outskirts", OutskirtsWords.title(List.of("Alex"), false));
        assertEquals("Government Outskirts", OutskirtsWords.title(List.of(), true));
        assertEquals("Alex's and Government Outskirts", OutskirtsWords.title(List.of("Alex"), true));
        assertEquals("Alex's, Sam's and Government Outskirts", OutskirtsWords.title(List.of("Alex", "Sam"), true));
        assertEquals("Your Outskirts", OutskirtsWords.title(List.of(), false, true));
        assertEquals("Your and Alex's Outskirts", OutskirtsWords.title(List.of("Alex"), false, true));
        assertEquals("", OutskirtsWords.title(List.of(), false));
    }
}

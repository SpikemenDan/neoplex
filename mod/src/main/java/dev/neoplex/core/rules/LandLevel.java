package dev.neoplex.core.rules;

import java.util.List;

/** Who may do something on someone's land. Each level includes the ones before it. */
public enum LandLevel {
    ONLY_ME("me", "Only Me"), TEAM("team", "Team"), FRIENDS("friends", "Friends & Allies"), EVERYONE("everyone", "Everyone");

    /** The word in /land access, and the label in the menu. */
    public final String word, label;

    LandLevel(String word, String label) {
        this.word = word;
        this.label = label;
    }

    /** What a setting really comes to: whoever can build can break a chest or a door, so nothing is stricter than building. */
    public LandLevel with(LandLevel build) { return compareTo(build) >= 0 ? this : build; }

    /** The levels that make sense for a setting while building is at this level. */
    public static List<LandLevel> from(LandLevel build) { return List.of(values()).subList(build.ordinal(), values().length); }

    /** The government has staff instead of a team, and its land is never open for everyone to build on. */
    public static List<LandLevel> forGovernment(boolean building, LandLevel build) {
        return from(build).stream().filter(l -> l != TEAM && !(building && l == EVERYONE)).toList();
    }

    public static LandLevel byWord(String word) {
        for (LandLevel l : values()) if (l.word.equals(word)) return l;
        return null;
    }
}

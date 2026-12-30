package dev.neoplex.core.rules;

import java.util.ArrayList;
import java.util.List;

/** What the Outskirts are called on screen, kept free of Minecraft classes so it can be unit-tested. */
public final class OutskirtsWords {
    /** "Alex's Outskirts", "Government Outskirts", or both where they overlap: "Alex's and Government Outskirts". */
    public static String title(List<String> players, boolean government) { return title(players, government, false); }

    /** yours: they are also (or only) the reader's own, "Your and Alex's Outskirts". */
    public static String title(List<String> players, boolean government, boolean yours) {
        List<String> who = new ArrayList<>();
        if (yours) who.add("Your");
        for (String p : players) who.add(p + "'s");
        if (government) who.add("Government");
        if (who.isEmpty()) return "";
        int last = who.size() - 1;
        return (last == 0 ? who.get(0) : String.join(", ", who.subList(0, last)) + " and " + who.get(last)) + " Outskirts";
    }

    private OutskirtsWords() {}
}

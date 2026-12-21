package dev.neoplex.core.gov;

import java.util.Locale;

/** Elected government roles. Elections happen outside the game; an admin assigns the winners. */
public enum Role {
    PRESIDENT("President", 1, "Leads the government, breaks tie votes, holds the emergency override"),
    ECONOMIST("Economist", 1, "Proposes rates and prices with /handle"),
    TREASURER("Treasurer", 1, "Runs the treasury and approves government spending"),
    MINISTER("Infrastructure Minister", 1, "Runs the warehouse, counters, trains and roads; hires employees"),
    SHERIFF("Sheriff", 1, "Starts bounties, collects court fines"),
    JUSTICE("Supreme Court justice", 3, "Hears cases with the logs and can overturn an emergency action");

    public final String pretty;
    public final int seats;
    public final String duties;

    Role(String pretty, int seats, String duties) {
        this.pretty = pretty;
        this.seats = seats;
        this.duties = duties;
    }

    public static Role parse(String s) {
        try {
            return valueOf(s.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

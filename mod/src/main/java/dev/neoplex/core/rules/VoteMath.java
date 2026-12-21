package dev.neoplex.core.rules;

/** Vote and pay rules, kept pure so they can be unit tested. */
public final class VoteMath {

    /** Votes needed: a share of active Protected players, never fewer than {@code min}. */
    public static int quorum(int activeProtected, double share, int min) {
        return Math.max(min, (int) Math.ceil(activeProtected * share));
    }

    /**
     * Result once voting ends: 1 = passed, 0 = failed, -1 = no quorum. A tie is broken by the president's vote
     * ({@code presidentVote}: 1 yes, 0 no, -1 didn't vote; a tie with no president vote fails).
     */
    public static int result(int yes, int no, int quorum, int presidentVote) {
        if (yes + no < quorum) return -1;
        if (yes > no) return 1;
        if (yes < no) return 0;
        return presidentVote == 1 ? 1 : 0;
    }

    /** Pay factor moves toward the index (100 = 1.0) but at most {@code maxChange} a day either way. */
    public static double nextPayFactor(double current, double index, double maxChange) {
        double target = index / 100.0;
        return Math.max(current * (1 - maxChange), Math.min(current * (1 + maxChange), target));
    }

    private VoteMath() {}
}

package dev.neoplex.core.rules;

/** Who outranks whom on a team. The names are Open Parties and Claims' party ranks. */
public final class TeamRank {
    public static final int LEADER = 3;

    /** 3 for the leader, 2 for a party admin, 1 for a moderator, 0 for everyone else. */
    public static int level(boolean leader, String rank) {
        return leader ? LEADER : "ADMIN".equals(rank) ? 2 : "MODERATOR".equals(rank) ? 1 : 0;
    }

    /** Moderators and up invite people. */
    public static boolean mayInvite(int level) { return level > 0; }

    /** Only someone of a lower rank can be removed, so never the leader. */
    public static boolean mayRemove(int mine, int theirs) { return mine > theirs; }

    private TeamRank() {}
}

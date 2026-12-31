package dev.neoplex.core;

import dev.neoplex.core.rules.TeamRank;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamRankTest {
    @Test
    void onlyHigherRanksRemoveAndPlainMembersCantInvite() {
        int leader = TeamRank.level(true, "ADMIN"), admin = TeamRank.level(false, "ADMIN"), moderator = TeamRank.level(false, "MODERATOR"), member = TeamRank.level(false, "MEMBER");
        assertTrue(TeamRank.mayRemove(leader, admin) && TeamRank.mayRemove(admin, moderator) && TeamRank.mayRemove(moderator, member));
        assertFalse(TeamRank.mayRemove(admin, leader) || TeamRank.mayRemove(admin, admin) || TeamRank.mayRemove(member, member));
        assertTrue(TeamRank.mayInvite(moderator));
        assertFalse(TeamRank.mayInvite(member) || TeamRank.mayInvite(TeamRank.level(false, "CLAIMER")));
    }

    @Test
    void adminsNameTheTeamAndOnlyRankPeopleBelowThem() {
        int leader = TeamRank.LEADER;
        assertTrue(TeamRank.mayName(leader) && TeamRank.mayName(2));
        assertFalse(TeamRank.mayName(1) || TeamRank.mayName(0));
        assertTrue(TeamRank.mayRank(leader, 2, 0) && TeamRank.mayRank(leader, 0, 2) && TeamRank.mayRank(2, 0, 1));
        assertFalse(TeamRank.mayRank(2, 0, 2) || TeamRank.mayRank(2, 2, 0) || TeamRank.mayRank(1, 0, 0) || TeamRank.mayRank(leader, leader, 0));
    }
}

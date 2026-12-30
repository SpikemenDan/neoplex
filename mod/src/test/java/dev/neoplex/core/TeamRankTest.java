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
}

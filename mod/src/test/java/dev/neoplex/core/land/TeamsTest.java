package dev.neoplex.core.land;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamsTest {
    @Test
    void onlyHigherRanksRemoveAndMembersCantInvite() {
        int leader = Teams.level(true, "MEMBER"), admin = Teams.level(false, "ADMIN"), moderator = Teams.level(false, "MODERATOR"), member = Teams.level(false, "MEMBER");
        assertTrue(leader > admin && admin > moderator && moderator > member);
        assertEquals(0, member);
        assertEquals(0, Teams.level(false, "CLAIMER"));
    }
}

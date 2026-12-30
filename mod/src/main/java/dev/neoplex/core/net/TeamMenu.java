package dev.neoplex.core.net;

import dev.neoplex.core.land.Teams;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.parties.party.member.api.IPartyMemberAPI;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** The Your Team page of the Land tab: make a team, invite people, answer invites, leave. */
final class TeamMenu {
    static final String PAGE = "team";

    /** The row on the Land page that opens it. */
    static Row link(ServerPlayer p) {
        var team = Teams.of(p.server, p.getUUID());
        int invites = team == null ? Teams.invites(p.server, p.getUUID()).size() : 0;
        String value = team != null ? count(team.getMemberCount(), "Member") : invites > 0 ? count(invites, "Invite") : "None Yet";
        return Row.link("minecraft:player_head", "Your Team", value, invites > 0 ? CORAL : GREY, MenuPayload.PAGE + PAGE);
    }

    static List<Row> rows(ServerPlayer p) {
        var server = p.server;
        UUID me = p.getUUID();
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Land", ""));
        rows.add(Row.section("Your Team"));
        var team = Teams.of(server, me);
        if (team == null) {
            rows.add(Row.note("People on a team can use each other's land. Quests and money stay your own."));
            var invites = Teams.invites(server, me);
            if (!invites.isEmpty()) rows.add(Row.section("Invites"));
            for (var t : invites) {
                String leader = t.getOwner().getUsername();
                rows.add(Row.row("minecraft:player_head", leader + "'s Team", count(t.getMemberCount(), "Member"), WHITE));
                rows.add(Row.button("Join " + leader, Row.confirm("Join " + leader + "'s Team?", "Everyone on it will be able to use your land, and you theirs. You can leave at any time.", "Join", "land team join " + leader)));
                rows.add(Row.button("Decline " + leader, "land team decline " + leader));
            }
            if (!invites.isEmpty()) rows.add(Row.section("Or Start Your Own"));
            rows.add(Row.button("Make a Team", "land team create")); // after the invites, so the first button is the one they came for
            return rows;
        }

        boolean removes = false, shutOut = false;
        List<IPartyMemberAPI> members = new ArrayList<>(team.getMemberInfoStream().toList());
        members.sort(java.util.Comparator.comparing((IPartyMemberAPI m) -> !m.isOwner()).thenComparing(m -> m.getUsername().toLowerCase(java.util.Locale.ROOT)));
        for (var m : members) {
            String name = m.getUsername();
            boolean online = server.getPlayerList().getPlayer(m.getUUID()) != null;
            String value = m.isOwner() ? "Leader" : online ? "Online" : "Offline";
            int color = m.isOwner() ? CORAL : online ? GREEN : GREY;
            if (!m.getUUID().equals(me)) shutOut |= !Teams.usesLandOf(server, me, m.getUUID());
            if (Teams.mayRemove(team, me, m.getUUID())) {
                removes = true;
                rows.add(Row.link("minecraft:player_head", name, value, color, Row.confirm("Remove " + name + "?", "They won't be able to use your team's land any more.", "Remove", "land team remove " + name)));
            } else rows.add(Row.row("minecraft:player_head", name, value, color));
        }
        if (removes) rows.add(Row.note("Click someone to remove them."));
        if (shutOut) rows.add(Row.note("Your land settings don't let everyone on your team use your land right now."));

        if (Teams.mayInvite(team, me)) {
            rows.add(Row.section("Invite"));
            rows.add(Row.input("Player Name", "", "Invite", "land team invite {}"));
            team.getInvitedPlayersStream().forEach(i -> rows.add(Row.link("minecraft:paper", i.getUsername(), "Invited", GREY,
                    Row.confirm("Cancel the Invite?", i.getUsername() + " won't be able to join any more.", "Cancel Invite", "land team cancel " + i.getUsername()))));
        }
        rows.add(Row.section(""));
        if (team.getOwner().getUUID().equals(me))
            rows.add(Row.button("Disband Team", Row.confirm("Disband Your Team?", "Everyone leaves it, and you can't use each other's land any more. Nobody loses any land.", "Disband", "land team disband")));
        else rows.add(Row.button("Leave Team", Row.confirm("Leave the Team?", "You and your team can't use each other's land any more. Your own land stays yours.", "Leave", "land team leave")));
        return rows;
    }

    private static String count(int n, String word) { return n + " " + word + (n == 1 ? "" : "s"); }

    private TeamMenu() {}
}

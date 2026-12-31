package dev.neoplex.core.net;

import dev.neoplex.core.land.MapColors;
import dev.neoplex.core.land.Teams;
import dev.neoplex.core.rules.TeamRank;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.parties.party.member.api.IPartyMemberAPI;
import xaero.pac.common.server.parties.party.api.IServerPartyAPI;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** The Your Team pages of the Status tab: "team" to make, join, name, color and leave a team, and "team:Alex" for one member. */
final class TeamMenu {
    private static final String PAGE = "team";

    static boolean owns(String page) { return page.equals(PAGE) || page.startsWith(PAGE + ":"); }

    /** The row on the Status page that opens it. */
    static Row link(ServerPlayer p) {
        var team = Teams.of(p.server, p.getUUID());
        String page = MenuPayload.PAGE + PAGE;
        if (team != null) return Row.link(banner(p.server, team), "Your Team", Teams.name(team), WHITE, page);
        int invites = Teams.invites(p.server, p.getUUID()).size();
        return Row.link("minecraft:white_banner", "Your Team", invites > 0 ? count(invites, "Invite") : "None Yet", invites > 0 ? CORAL : GREY, page);
    }

    /** A banner in the team's color. */
    private static String banner(MinecraftServer server, IServerPartyAPI team) {
        return "minecraft:" + MapColors.NAMES[MapColors.teamIndex(server, team.getId())].toLowerCase(Locale.ROOT).replace(' ', '_') + "_banner";
    }

    static List<Row> rows(ServerPlayer p, String page) {
        var team = Teams.of(p.server, p.getUUID());
        if (team == null) return none(p);
        var member = page.equals(PAGE) ? null : Teams.member(team, page.substring(PAGE.length() + 1));
        return member == null ? team(p, team) : member(p, team, member);
    }

    /** Not on a team: invites to answer, and a button to start one. */
    private static List<Row> none(ServerPlayer p) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Status", ""));
        rows.add(Row.section("Your Team"));
        rows.add(Row.note("People on a team can use each other's land. Quests and money stay your own."));
        var invites = Teams.invites(p.server, p.getUUID());
        if (!invites.isEmpty()) rows.add(Row.section("Invites"));
        for (var t : invites) {
            String name = Teams.name(t), leader = t.getOwner().getUsername();
            rows.add(Row.row(banner(p.server, t), name, "Led by " + leader + " \u00b7 " + count(t.getMemberCount(), "Member"), WHITE));
            rows.add(Row.button("Decline " + name, "land team decline " + leader));
            rows.add(Row.button("Join " + name, Row.confirm("Join " + name + "?", "Everyone on it will be able to use your land, and you theirs. You can leave at any time.", "Join", "land team join " + leader)));
        }
        if (!invites.isEmpty()) rows.add(Row.section("Or Start Your Own"));
        rows.add(Row.button("Make a Team", "land team create"));
        return rows;
    }

    private static List<Row> team(ServerPlayer p, IServerPartyAPI team) {
        var server = p.server;
        UUID me = p.getUUID();
        int mine = Teams.level(team, me);
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Status", ""));
        rows.add(Row.section(Teams.name(team)));

        rows.add(Row.section("Members"));
        boolean shutOut = false;
        List<IPartyMemberAPI> members = new ArrayList<>(team.getMemberInfoStream().toList());
        members.sort(Comparator.comparing((IPartyMemberAPI m) -> -Teams.level(team, m.getUUID())).thenComparing(m -> m.getUsername().toLowerCase(Locale.ROOT)));
        for (var m : members) {
            String name = m.getUsername();
            boolean online = server.getPlayerList().getPlayer(m.getUUID()) != null;
            int theirs = Teams.level(team, m.getUUID());
            String value = theirs > 0 ? rank(theirs) : online ? "Online" : "Offline";
            int color = m.isOwner() ? CORAL : online ? GREEN : GREY;
            if (!m.getUUID().equals(me)) shutOut |= !Teams.usesLandOf(server, me, m.getUUID());
            if (TeamRank.mayName(mine) && mine > theirs) rows.add(Row.link("minecraft:player_head", name, value, color, MenuPayload.PAGE + PAGE + ":" + name));
            else if (Teams.mayRemove(team, me, m.getUUID())) rows.add(Row.link("minecraft:player_head", name, value, color, remove(name)));
            else rows.add(Row.row("minecraft:player_head", name, value, color));
        }
        if (shutOut) rows.add(Row.note("Your land settings don't let everyone on your team use your land right now."));

        if (Teams.mayInvite(team, me)) {
            rows.add(Row.section("Invite"));
            rows.add(Row.input("Player Name", "", "Invite", "land team invite {}"));
            team.getInvitedPlayersStream().forEach(i -> rows.add(Row.link("minecraft:paper", i.getUsername(), "Invited", GREY,
                    Row.confirm("Cancel the Invite?", i.getUsername() + " won't be able to join any more.", "Cancel Invite", "land team cancel " + i.getUsername()))));
        }

        boolean names = TeamRank.mayName(mine), colors = MapColors.canEditTeam(p);
        if (names || colors) rows.add(Row.section(names ? "Name and Color" : "Color"));
        if (names) rows.add(Row.input("Name", Teams.name(team), "land team name {}"));
        if (colors) {
            StringBuilder hex = new StringBuilder();
            for (int c : MapColors.RGB) hex.append(hex.isEmpty() ? "" : ",").append(Integer.toHexString(c));
            rows.add(new Row(MenuPayload.SWATCH, "", String.join("|", MapColors.NAMES), hex.toString(), MapColors.teamIndex(server, team.getId()), "land teamcolor {}"));
        }

        rows.add(Row.section(""));
        boolean shares = Teams.shares(p);
        rows.add(Row.link("minecraft:compass", "Share Your Location", shares ? "On" : "Off", shares ? GREEN : GREY, "land team share " + (shares ? "off" : "on")));
        if (team.getOwner().getUUID().equals(me))
            rows.add(Row.button("Disband Team", Row.confirm("Disband Your Team?", "Everyone leaves it, and you can't use each other's land any more. Nobody loses any land.", "Disband", "land team disband")));
        else rows.add(Row.button("Leave Team", Row.confirm("Leave the Team?", "You and your team can't use each other's land any more. Your own land stays yours.", "Leave", "land team leave")));
        return rows;
    }

    /** One member, for those who can change their rank. */
    private static List<Row> member(ServerPlayer p, IServerPartyAPI team, IPartyMemberAPI m) {
        int mine = Teams.level(team, p.getUUID()), theirs = Teams.level(team, m.getUUID());
        String name = m.getUsername();
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Your Team", PAGE));
        rows.add(Row.section(name));
        if (TeamRank.mayName(mine) && mine > theirs) {
            rows.add(Row.section("Rank"));
            for (int to = 0; to < Math.min(mine, TeamRank.LEADER); to++)
                rows.add(Row.button((to == theirs ? "\u2022 " : "") + rank(to), "land team " + rank(to).toLowerCase(Locale.ROOT) + " " + name));
            rows.add(Row.note("Moderators invite and remove people and pick the color." + (mine == TeamRank.LEADER ? " Admins can also change the name and ranks." : "")));
        }
        if (Teams.mayRemove(team, p.getUUID(), m.getUUID())) {
            rows.add(Row.section(""));
            if (mine == TeamRank.LEADER) rows.add(Row.button("Hand Over the Team", Row.confirm("Make " + name + " the Leader?", "You stay on the team as an admin. Only " + name + " can hand it back.", "Hand Over", "land team leader " + name)));
            rows.add(Row.button("Remove From Team", remove(name)));
        }
        return rows;
    }

    private static String remove(String name) {
        return Row.confirm("Remove " + name + "?", "They won't be able to use your team's land any more.", "Remove", "land team remove " + name);
    }

    private static String rank(int level) { return level == TeamRank.LEADER ? "Leader" : level == 2 ? "Admin" : level == 1 ? "Moderator" : "Member"; }

    private static String count(int n, String word) { return n + " " + word + (n == 1 ? "" : "s"); }

    private TeamMenu() {}
}

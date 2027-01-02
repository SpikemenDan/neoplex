package dev.neoplex.core.net;

import dev.neoplex.core.land.MapColors;
import dev.neoplex.core.land.TeamChat;
import dev.neoplex.core.land.Teams;
import dev.neoplex.core.rules.PickList;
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
    private static final String PAGE = "team", CHAT = "teamchat", ALLIES = "teamallies";

    static boolean owns(String page) { return page.equals(PAGE) || page.startsWith(PAGE + ":") || page.equals(CHAT) || page.split("\\?", 2)[0].equals(ALLIES); }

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
        if (page.equals(CHAT)) return chat(p);
        if (page.startsWith(ALLIES)) return allies(p, team, page);
        var member = page.equals(PAGE) ? null : Teams.member(team, page.substring(PAGE.length() + 1));
        int mine = Teams.level(team, p.getUUID());
        boolean ranks = member != null && TeamRank.mayName(mine) && mine > Teams.level(team, member.getUUID()); // not after a removal or a hand over with the page open
        return ranks ? member(team, member, mine) : team(p, team);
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

        var said = TeamChat.said(p);
        int allies = team.getAllyCount();
        rows.add(Row.link("minecraft:writable_book", "Team Chat", said.isEmpty() ? "" : said.get(0).name() + ", " + ago(said.get(0).at()), GREY, MenuPayload.PAGE + CHAT));
        rows.add(Row.link("minecraft:white_banner", "Allied Teams", allies == 0 ? "None" : String.valueOf(allies), GREY, MenuPayload.PAGE + ALLIES));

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
        if (Teams.mayInvite(team, me)) {
            team.getInvitedPlayersStream().forEach(i -> rows.add(Row.link("minecraft:paper", i.getUsername(), "Invited", GREY,
                    Row.confirm("Cancel the Invite?", i.getUsername() + " won't be able to join any more.", "Cancel Invite", "land team cancel " + i.getUsername()))));
            rows.add(Row.input("Player Name", "", "Invite", "land team invite {}"));
        }

        if (shutOut) rows.add(Row.note("Your land settings don't let everyone on your team use your land right now."));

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

    /** What the team said lately, the newest on top, under a box to say something. */
    private static List<Row> chat(ServerPlayer p) {
        List<Row> rows = new ArrayList<>(List.of(Row.back("Your Team", PAGE), Row.section("Team Chat")));
        rows.add(Row.input("Message", "", "Send", "opm {}"));
        var said = TeamChat.said(p);
        if (!said.isEmpty()) rows.add(Row.section(""));
        for (var l : said) {
            rows.add(Row.row("minecraft:player_head", l.name(), ago(l.at()), GREY));
            rows.add(new Row(MenuPayload.NOTE, "", l.text(), "", WHITE, "")); // darker than an explanation
        }
        return rows;
    }

    /** Teams this one counts as allies, and for those who may choose, the others: first the ones that already count it as theirs. */
    private static List<Row> allies(ServerPlayer p, IServerPartyAPI team, String page) {
        List<Row> rows = new ArrayList<>(List.of(Row.back("Your Team", PAGE), Row.section("Allied Teams")));
        boolean picks = Teams.mayInvite(team, p.getUUID());
        List<PickList.Entry<IServerPartyAPI>> more = new ArrayList<>();
        rows.add(Row.section("Your Allies"));
        for (var t : Teams.others(p.server, team)) {
            String name = Teams.name(t);
            if (!team.isAlly(t.getId())) { more.add(new PickList.Entry<>(t, name, t.isAlly(team.getId()))); continue; }
            boolean both = t.isAlly(team.getId());
            rows.add(Row.row(banner(p.server, t), name, both ? "Allies" : "Waiting for Them", both ? GREEN : GREY));
            if (picks) rows.add(Row.button("Remove " + name, Row.confirm("Stop Being Allies With " + name + "?", "They're told.", "Stop", "land team unally " + t.getId())));
        }
        if (rows.size() == 3) rows.add(Row.note("None yet."));
        if (!picks || more.isEmpty()) return rows;
        rows.add(Row.section("Other Teams"));
        int at = page.indexOf('?');
        String typed = at < 0 ? "" : page.substring(at + 1);
        if (more.size() >= PickList.SEARCH_FROM || !typed.isEmpty()) rows.add(Row.input("Name", typed, "Search", MenuPayload.PAGE + ALLIES + "?{}"));
        var found = PickList.find(more, typed);
        for (var t : found.shown()) {
            boolean wants = t.isAlly(team.getId());
            String name = Teams.name(t);
            rows.add(Row.link(banner(p.server, t), name, wants ? "Wants to Be Allies" : "Led by " + t.getOwner().getUsername(), wants ? CORAL : GREY, Row.confirm("Be Allies With " + name + "?",
                    wants ? "They added your team already. It doesn't open your land to them." : "They're told. It counts once they add your team too. It doesn't open your land to them.", "Add Them", "land team ally " + t.getId())));
        }
        if (found.shown().isEmpty()) rows.add(Row.note("No team by that name."));
        if (found.more() > 0) rows.add(Row.note("And " + found.more() + " more."));
        return rows;
    }

    /** One member, for those who can change their rank. */
    private static List<Row> member(IServerPartyAPI team, IPartyMemberAPI m, int mine) {
        int theirs = Teams.level(team, m.getUUID());
        boolean leads = mine == TeamRank.LEADER;
        String name = m.getUsername();
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Your Team", PAGE));
        rows.add(Row.section(name));
        rows.add(Row.section("Rank"));
        for (int to = 0; to < mine; to++)
            rows.add(Row.button((to == theirs ? "\u2022 " : "") + rank(to), "land team " + rank(to).toLowerCase(Locale.ROOT) + " " + name));
        rows.add(Row.note("Moderators invite and remove people and pick the color." + (leads ? " Admins can also change the name and ranks." : "")));
        rows.add(Row.section(""));
        if (leads) rows.add(Row.button("Hand Over the Team", Row.confirm("Make " + name + " the Leader?", "You stay on the team as an admin. Only " + name + " can hand it back.", "Hand Over", "land team leader " + name)));
        rows.add(Row.button("Remove From Team", remove(name)));
        return rows;
    }

    private static String remove(String name) {
        return Row.confirm("Remove " + name + "?", "They won't be able to use your team's land any more.", "Remove", "land team remove " + name);
    }

    private static String rank(int level) { return level == TeamRank.LEADER ? "Leader" : level == 2 ? "Admin" : level == 1 ? "Moderator" : "Member"; }

    private static String count(int n, String word) { return n + " " + word + (n == 1 ? "" : "s"); }

    private TeamMenu() {}
}

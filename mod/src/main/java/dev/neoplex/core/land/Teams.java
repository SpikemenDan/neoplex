package dev.neoplex.core.land;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.neoplex.core.Notify;
import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.TeamName;
import dev.neoplex.core.rules.TeamRank;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.parties.party.member.api.IPartyMemberAPI;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.parties.party.api.IPartyManagerAPI;
import xaero.pac.common.server.parties.party.api.IServerPartyAPI;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Teams for sharing land. A team is an Open Parties and Claims party, the same one its own menu shows, so nothing new is
 * stored here: this only makes parties easy to find and run from the Neoplex menu and /land team. Quest teams (FTB Teams)
 * are something else and stay off, so quests and their money are each player's own.
 */
public final class Teams {
    /** The same limits as maxPartyMembers, maxPartyInvites and maxPartyAllies in the pack's Open Parties and Claims settings. */
    static final int MAX_MEMBERS = 64, MAX_INVITES = 16, MAX_ALLIES = 64;

    private static IPartyManagerAPI parties(MinecraftServer server) { return Opac.api(server).getPartyManager(); }

    /** The player's team, or null. */
    public static IServerPartyAPI of(MinecraftServer server, UUID player) { return parties(server).getPartyByMember(player); }

    /** Teams that have invited this player. */
    public static List<IServerPartyAPI> invites(MinecraftServer server, UUID player) {
        return parties(server).getAllStream().filter(t -> t.isInvited(player)).toList();
    }

    /** The name everyone sees: the one Open Parties and Claims keeps for the party, or "Alex's Team" until it has one. */
    public static String name(IServerPartyAPI t) {
        String own = t.getEffectiveName(), first = t.getOwner().getUsername() + "'s Team";
        return own.equals(t.getDefaultName()) ? first : TeamName.shown(own, first);
    }

    /** 3 for the leader, 2 for a team admin, 1 for a moderator, 0 for everyone else. */
    public static int level(IServerPartyAPI t, UUID player) {
        var m = t.getMemberInfo(player);
        return m == null ? 0 : TeamRank.level(m.isOwner(), m.getRank().name());
    }

    /** May this player invite people? The leader, and anyone made an admin or moderator in the parties menu. */
    public static boolean mayInvite(IServerPartyAPI t, UUID player) { return TeamRank.mayInvite(level(t, player)); }

    public static boolean mayRemove(IServerPartyAPI t, UUID player, UUID other) {
        return TeamRank.mayRemove(level(t, player), level(t, other));
    }

    /** Can the player's team see where they are? */
    public static boolean shares(ServerPlayer p) {
        return config(p.server, p.getUUID()).getEffective(PlayerConfigOptions.SHARE_LOCATION_WITH_PARTY);
    }

    private static IPlayerConfigAPI config(MinecraftServer server, UUID player) { return Opac.api(server).getPlayerConfigManager().getLoadedConfig(player); }

    /** Does the owner's main land setting let this player use their land? */
    public static boolean usesLandOf(MinecraftServer server, UUID owner, UUID player) {
        var config = Opac.api(server).getPlayerConfigManager().getLoadedConfig(owner);
        if (LandAccess.isBlocked(config, null, player)) return false;
        var group = config.getPlayerGroups().get(config.getFromEffectiveConfig(PlayerConfigOptions.FULL_ACCESS));
        return group != null && group.isInGroup(config, player);
    }

    static String create(ServerPlayer p) {
        if (of(p.server, p.getUUID()) != null) return "You're already on a team.";
        if (parties(p.server).createPartyForOwner(p) == null) return "Couldn't make a team. Try again in a moment.";
        config(p.server, p.getUUID()).tryToSet(PlayerConfigOptions.PARTY_NAME, ""); // a team they had before may have left its name
        p.server.getCommands().sendCommands(p); // teams have commands of their own, like /opm to talk to it
        return "You made a team. Invite your friends to it.";
    }

    static String rename(ServerPlayer p, String typed) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null) return "You aren't on a team.";
        if (!TeamRank.mayName(level(t, p.getUUID()))) return "Only your team's leader and admins can name it.";
        String name = TeamName.clean(typed), first = t.getOwner().getUsername() + "'s Team", problem = TeamName.problem(name);
        if (problem != null) return problem;
        if (parties(p.server).getAllStream().anyMatch(o -> !o.getId().equals(t.getId()) && TeamName.same(name(o), name))) return "Another team has that name.";
        // Kept where Open Parties and Claims keeps it, in the leader's settings, so its own screens show it too
        if (config(p.server, t.getOwner().getUUID()).tryToSet(PlayerConfigOptions.PARTY_NAME, name.equals(first) ? "" : name) != IPlayerConfigAPI.SetResult.SUCCESS)
            return "This server doesn't let teams change their name.";
        t.getOnlineMemberStream().filter(m -> m != p).forEach(m -> Notify.bar(m, "Your team is called " + name + " now"));
        return "Your team is called " + name + " now.";
    }

    static String rank(ServerPlayer p, String name, PartyMemberRank to) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null) return "You aren't on a team.";
        var m = member(t, name);
        if (m == null) return name + " isn't on your team.";
        if (!TeamRank.mayRank(level(t, p.getUUID()), level(t, m.getUUID()), TeamRank.level(false, to.name()))) return "You can't change " + m.getUsername() + "'s rank to that.";
        if (!t.setRank(m, to)) return "Couldn't change " + m.getUsername() + "'s rank.";
        String now = (to == PartyMemberRank.ADMIN ? "an admin" : "a " + to.name().toLowerCase(Locale.ROOT)) + " of ";
        ServerPlayer them = p.server.getPlayerList().getPlayer(m.getUUID());
        if (them != null) {
            p.server.getCommands().sendCommands(them);
            Notify.bar(them, "You're " + now + name(t) + " now");
        }
        return m.getUsername() + " is " + now + "your team now.";
    }

    /** Hands the team to another member. It keeps its name, which lives in the leader's settings. */
    static String lead(ServerPlayer p, String name) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null || level(t, p.getUUID()) != TeamRank.LEADER) return "Only your team's leader can choose a new one.";
        var m = member(t, name);
        if (m == null) return name + " isn't on your team.";
        UUID to = m.getUUID();
        if (to.equals(p.getUUID())) return "You already lead your team.";
        String called = config(p.server, p.getUUID()).getEffective(PlayerConfigOptions.PARTY_NAME), who = m.getUsername();
        if (!((IServerParty<?, ?, ?>) t).changeOwner(to, who)) return "Couldn't make " + who + " the leader.";
        config(p.server, to).tryToSet(PlayerConfigOptions.PARTY_NAME, called);
        config(p.server, p.getUUID()).tryToSet(PlayerConfigOptions.PARTY_NAME, "");
        ServerPlayer them = p.server.getPlayerList().getPlayer(to);
        p.server.getCommands().sendCommands(p);
        if (them != null) p.server.getCommands().sendCommands(them);
        Notify.notice(p.server, to, p.getGameProfile().getName() + " made you the leader of " + name(t) + ".");
        return who + " leads your team now.";
    }

    static String share(ServerPlayer p, boolean on) {
        if (config(p.server, p.getUUID()).tryToSet(PlayerConfigOptions.SHARE_LOCATION_WITH_PARTY, on) != IPlayerConfigAPI.SetResult.SUCCESS) return "This server doesn't let players change that.";
        return on ? "Your team can see where you are." : "Your team can't see where you are now.";
    }

    static String invite(ServerPlayer p, String name) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null) return "Make a team first.";
        if (!mayInvite(t, p.getUUID())) return "Only your team's leader can invite people.";
        UUID who = known(p.server, name);
        if (who == null) return "Nobody called " + name + " has played here.";
        String real = nameOf(p.server, who);
        if (t.getMemberInfo(who) != null) return real + " is already on your team.";
        if (of(p.server, who) != null) return real + " is on another team. They have to leave it first.";
        if (t.isInvited(who)) return real + " already has your invite.";
        if (t.getMemberCount() >= MAX_MEMBERS) return "Your team is full.";
        if (t.getInviteCount() >= MAX_INVITES) return "Your team has too many open invites. Cancel one first.";
        if (t.invitePlayer(who, real) == null) return "Couldn't invite " + real + ".";
        String asks = p.getGameProfile().getName() + " invited you to " + name(t);
        Notify.notice(p.server, who, "team:" + t.getId(), asks + ". Answer on the Your Team page of the Status tab.", asks);
        return "Invited " + real + ".";
    }

    static String cancel(ServerPlayer p, String name) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null || !mayInvite(t, p.getUUID())) return "Only your team's leader can cancel invites.";
        UUID who = known(p.server, name);
        if (who == null || t.uninvitePlayer(who) == null) return name + " has no invite.";
        return "Cancelled the invite for " + nameOf(p.server, who) + ".";
    }

    static String join(ServerPlayer p, String leader) {
        if (of(p.server, p.getUUID()) != null) return "Leave your team first.";
        IServerPartyAPI t = invitedBy(p, leader);
        if (t == null) return "You have no invite from " + leader + ".";
        if (t.getMemberCount() >= MAX_MEMBERS) return "That team is full.";
        String name = p.getGameProfile().getName();
        if (t.addMember(p.getUUID(), null, name) == null) return "Couldn't join. Try again in a moment.";
        if (t.isInvited(p.getUUID())) t.uninvitePlayer(p.getUUID());
        t.getOnlineMemberStream().filter(m -> m != p).forEach(m -> Notify.bar(m, name + " joined your team"));
        p.server.getCommands().sendCommands(p);
        return "You joined " + name(t) + ".";
    }

    static String decline(ServerPlayer p, String leader) {
        IServerPartyAPI t = invitedBy(p, leader);
        if (t == null || t.uninvitePlayer(p.getUUID()) == null) return "You have no invite from " + leader + ".";
        return "Declined the invite to " + name(t) + ".";
    }

    /** Another team by its id, or by its leader's name. */
    private static IServerPartyAPI team(MinecraftServer server, String who) {
        try { return parties(server).getPartyById(UUID.fromString(who)); } catch (IllegalArgumentException e) {
            return parties(server).getAllStream().filter(t -> t.getOwner().getUsername().equalsIgnoreCase(who)).findFirst().orElse(null);
        }
    }

    /** Every team but the player's own. */
    public static List<IServerPartyAPI> others(MinecraftServer server, IServerPartyAPI mine) {
        return parties(server).getAllStream().filter(t -> !t.getId().equals(mine.getId())).toList();
    }

    /** Counts another team as an ally, or stops. Each team decides for itself, so it takes both to be allies of each other. */
    static String ally(ServerPlayer p, String who, boolean on) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null) return "You aren't on a team.";
        if (!mayInvite(t, p.getUUID())) return "Only your team's leader, admins and moderators can choose allies.";
        IServerPartyAPI o = team(p.server, who);
        if (o == null || o.getId().equals(t.getId())) return "There's no other team like that.";
        if (t.isAlly(o.getId()) == on) return name(o) + (on ? " is already your ally." : " isn't your ally.");
        if (on && t.getAllyCount() >= MAX_ALLIES) return "Your team has too many allies.";
        if (on) t.addAllyParty(o.getId()); else t.removeAllyParty(o.getId());
        String news = name(t) + (on ? " counts your team as an ally" : " doesn't count your team as an ally any more");
        o.getOnlineMemberStream().forEach(m -> Notify.bar(m, news));
        t.getOnlineMemberStream().filter(m -> m != p).forEach(m -> Notify.bar(m, name(o) + (on ? " is an ally now" : " isn't an ally any more")));
        return name(o) + (on ? o.isAlly(t.getId()) ? " and your team are allies now." : " is your ally now. Ask them to add your team too." : " isn't your ally any more.");
    }

    static String leave(ServerPlayer p) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null) return "You aren't on a team.";
        if (level(t, p.getUUID()) == TeamRank.LEADER) return "You lead this team. Make someone else the leader first, or disband it.";
        if (t.removeMember(p.getUUID()) == null) return "Couldn't leave. Try again in a moment.";
        t.getOnlineMemberStream().forEach(m -> Notify.bar(m, p.getGameProfile().getName() + " left your team"));
        return "You left " + name(t) + ".";
    }

    static String remove(ServerPlayer p, String name) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null) return "You aren't on a team.";
        var m = member(t, name);
        if (m == null) return name + " isn't on your team.";
        if (!mayRemove(t, p.getUUID(), m.getUUID())) return "You can't remove " + m.getUsername() + ".";
        if (t.removeMember(m.getUUID()) == null) return "Couldn't remove " + m.getUsername() + ".";
        Notify.notice(p.server, m.getUUID(), "You were removed from " + name(t) + ".");
        return "Removed " + m.getUsername() + " from your team.";
    }

    static String disband(ServerPlayer p) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null || level(t, p.getUUID()) != TeamRank.LEADER) return "Only a team's leader can disband it.";
        List<UUID> others = t.getMemberInfoStream().map(m -> m.getUUID()).filter(u -> !u.equals(p.getUUID())).toList();
        String name = name(t);
        parties(p.server).removeParty(t);
        config(p.server, p.getUUID()).tryToSet(PlayerConfigOptions.PARTY_NAME, "");
        for (UUID u : others) Notify.notice(p.server, u, p.getGameProfile().getName() + " disbanded " + name + ".");
        return "Your team is disbanded.";
    }

    /** Someone on the team, by name in any case. */
    public static IPartyMemberAPI member(IServerPartyAPI t, String name) {
        return t.getMemberInfoStream().filter(m -> m.getUsername().equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    private static IServerPartyAPI invitedBy(ServerPlayer p, String leader) {
        return invites(p.server, p.getUUID()).stream().filter(t -> t.getOwner().getUsername().equalsIgnoreCase(leader)).findFirst().orElse(null);
    }

    /** A player by name: online first, then anyone who has played here. Never guesses an id for a name nobody uses. */
    static UUID known(MinecraftServer server, String name) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) return online.getUUID();
        for (var e : PPData.get(server).players.entrySet()) if (name.equalsIgnoreCase(e.getValue().lastName)) return e.getKey();
        return null;
    }

    static String nameOf(MinecraftServer server, UUID player) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        return online != null ? online.getGameProfile().getName() : PPData.get(server).player(player).lastName;
    }

    private interface Act { String run(ServerPlayer p, String name); }

    private static final SuggestionProvider<CommandSourceStack> ONLINE = (c, b) -> SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), b);

    /** /land team ... */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        var team = literal("team")
                .then(literal("create").executes(c -> act(c, null, (p, n) -> create(p))))
                .then(literal("leave").executes(c -> act(c, null, (p, n) -> leave(p))))
                .then(literal("disband").executes(c -> act(c, null, (p, n) -> disband(p))))
                .then(literal("name").then(argument("name", StringArgumentType.greedyString()).executes(c -> act(c, "name", Teams::rename))))
                .then(literal("share").then(literal("on").executes(c -> act(c, null, (p, n) -> share(p, true))))
                        .then(literal("off").executes(c -> act(c, null, (p, n) -> share(p, false)))));
        named(team, "leader", Teams::lead);
        for (PartyMemberRank r : List.of(PartyMemberRank.MEMBER, PartyMemberRank.MODERATOR, PartyMemberRank.ADMIN))
            named(team, r.name().toLowerCase(Locale.ROOT), (p, n) -> rank(p, n, r));
        named(team, "invite", Teams::invite);
        named(team, "cancel", Teams::cancel);
        named(team, "join", Teams::join);
        named(team, "decline", Teams::decline);
        named(team, "remove", Teams::remove);
        named(team, "ally", (p, n) -> ally(p, n, true));
        named(team, "unally", (p, n) -> ally(p, n, false));
        return team;
    }

    private static void named(LiteralArgumentBuilder<CommandSourceStack> team, String word, Act act) {
        team.then(literal(word).then(argument("player", StringArgumentType.word()).suggests(ONLINE).executes(c -> act(c, "player", act))));
    }

    private static int act(CommandContext<CommandSourceStack> c, String arg, Act act) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        c.getSource().sendSystemMessage(Theme.msg(act.run(p, arg == null ? "" : StringArgumentType.getString(c, arg))));
        return 1;
    }

    private Teams() {}
}

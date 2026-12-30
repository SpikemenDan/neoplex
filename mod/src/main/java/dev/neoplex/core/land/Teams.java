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
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.server.parties.party.api.IPartyManagerAPI;
import xaero.pac.common.server.parties.party.api.IServerPartyAPI;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;

import java.util.List;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Teams for sharing land. A team is an Open Parties and Claims party, the same one its own menu shows, so nothing new is
 * stored here: this only makes parties easy to find and run from the Neoplex menu and /land team. Quest teams (FTB Teams)
 * are something else and stay off, so quests and their money are each player's own.
 */
public final class Teams {
    /** The same limits as maxPartyMembers and maxPartyInvites in the pack's Open Parties and Claims settings. */
    static final int MAX_MEMBERS = 64, MAX_INVITES = 16;

    private static IPartyManagerAPI parties(MinecraftServer server) { return Opac.api(server).getPartyManager(); }

    /** The player's team, or null. */
    public static IServerPartyAPI of(MinecraftServer server, UUID player) { return parties(server).getPartyByMember(player); }

    /** Teams that have invited this player. */
    public static List<IServerPartyAPI> invites(MinecraftServer server, UUID player) {
        return parties(server).getAllStream().filter(t -> t.isInvited(player)).toList();
    }

    /** 3 for the leader, 2 for a party admin, 1 for a moderator, 0 for everyone else. */
    static int level(boolean leader, String rank) {
        return leader ? 3 : "ADMIN".equals(rank) ? 2 : "MODERATOR".equals(rank) ? 1 : 0;
    }

    static int level(IServerPartyAPI t, UUID player) {
        var m = t.getMemberInfo(player);
        return m == null ? 0 : level(m.isOwner(), m.getRank().name());
    }

    /** May this player invite people? The leader, and anyone made an admin or moderator in the parties menu. */
    public static boolean mayInvite(IServerPartyAPI t, UUID player) { return level(t, player) > 0; }

    /** May this player remove that one? Only someone of a lower rank, so never the leader. */
    public static boolean mayRemove(IServerPartyAPI t, UUID player, UUID other) {
        return !player.equals(other) && level(t, player) > level(t, other);
    }

    /** Does the owner's main land setting let this player use their land? */
    public static boolean usesLandOf(MinecraftServer server, UUID owner, UUID player) {
        var config = Opac.api(server).getPlayerConfigManager().getLoadedConfig(owner);
        var group = config.getPlayerGroups().get(config.getFromEffectiveConfig(PlayerConfigOptions.FULL_ACCESS));
        return group != null && group.isInGroup(config, player);
    }

    static String create(ServerPlayer p) {
        if (of(p.server, p.getUUID()) != null) return "You're already on a team.";
        if (parties(p.server).createPartyForOwner(p) == null) return "Couldn't make a team. Try again in a moment.";
        return "You made a team. Invite your friends to it.";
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
        String leader = t.getOwner().getUsername();
        Notify.notice(p.server, who, "team:" + t.getId(), leader + "'s team invited you. Join on the Your Team page of the Land tab, or type /land team join " + leader + ".",
                leader + "'s team invited you");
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
        return "You joined " + t.getOwner().getUsername() + "'s team.";
    }

    static String decline(ServerPlayer p, String leader) {
        IServerPartyAPI t = invitedBy(p, leader);
        if (t == null || t.uninvitePlayer(p.getUUID()) == null) return "You have no invite from " + leader + ".";
        return "Declined the invite from " + t.getOwner().getUsername() + ".";
    }

    static String leave(ServerPlayer p) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null) return "You aren't on a team.";
        if (level(t, p.getUUID()) == 3) return "You lead this team, so you can only disband it.";
        if (t.removeMember(p.getUUID()) == null) return "Couldn't leave. Try again in a moment.";
        t.getOnlineMemberStream().forEach(m -> Notify.bar(m, p.getGameProfile().getName() + " left your team"));
        return "You left " + t.getOwner().getUsername() + "'s team.";
    }

    static String remove(ServerPlayer p, String name) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null) return "You aren't on a team.";
        var m = t.getMemberInfoStream().filter(x -> x.getUsername().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (m == null) return name + " isn't on your team.";
        if (!mayRemove(t, p.getUUID(), m.getUUID())) return "You can't remove " + m.getUsername() + ".";
        if (t.removeMember(m.getUUID()) == null) return "Couldn't remove " + m.getUsername() + ".";
        Notify.notice(p.server, m.getUUID(), t.getOwner().getUsername() + "'s team removed you.");
        return "Removed " + m.getUsername() + " from your team.";
    }

    static String disband(ServerPlayer p) {
        IServerPartyAPI t = of(p.server, p.getUUID());
        if (t == null || level(t, p.getUUID()) != 3) return "Only a team's leader can disband it.";
        List<UUID> others = t.getMemberInfoStream().map(m -> m.getUUID()).filter(u -> !u.equals(p.getUUID())).toList();
        parties(p.server).removeParty(t);
        for (UUID u : others) Notify.notice(p.server, u, p.getGameProfile().getName() + " disbanded your team.");
        return "Your team is disbanded.";
    }

    private static IServerPartyAPI invitedBy(ServerPlayer p, String leader) {
        return invites(p.server, p.getUUID()).stream().filter(t -> t.getOwner().getUsername().equalsIgnoreCase(leader)).findFirst().orElse(null);
    }

    /** A player by name: online first, then anyone who has played here. Never guesses an id for a name nobody uses. */
    private static UUID known(MinecraftServer server, String name) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) return online.getUUID();
        for (var e : PPData.get(server).players.entrySet()) if (name.equalsIgnoreCase(e.getValue().lastName)) return e.getKey();
        return null;
    }

    private static String nameOf(MinecraftServer server, UUID player) {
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
                .then(literal("disband").executes(c -> act(c, null, (p, n) -> disband(p))));
        named(team, "invite", Teams::invite);
        named(team, "cancel", Teams::cancel);
        named(team, "join", Teams::join);
        named(team, "decline", Teams::decline);
        named(team, "remove", Teams::remove);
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

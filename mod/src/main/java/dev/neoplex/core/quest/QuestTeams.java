package dev.neoplex.core.quest;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.Notify;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Closes the quest teams (FTB Teams parties) made before quests were per player, so land teams are the only teams.
 * Each member first gets a copy of the team's quest progress and claimed rewards in their own quest book, then the team
 * is left by everyone, which deletes it (FTB Teams keeps the file in its "deleted" folder). Quest money is recorded per
 * player and reward in QuestMoney, so nobody is paid for the same quest twice. All reflection: both mods are optional.
 */
public final class QuestTeams {
    /** Closes every quest team. A team whose progress can't be copied is left as it is. Returns how many were closed. */
    static int closeAll(MinecraftServer server) {
        if (!ModList.get().isLoaded("ftbteams") || !ModList.get().isLoaded("ftbquests")) return 0;
        int closed = 0;
        try {
            Object api = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI").getMethod("api").invoke(null);
            Object manager = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI$API").getMethod("getManager").invoke(api);
            Class<?> team = Class.forName("dev.ftb.mods.ftbteams.api.Team");
            Collection<?> teams = (Collection<?>) Class.forName("dev.ftb.mods.ftbteams.api.TeamManager").getMethod("getTeams").invoke(manager);
            for (Object t : new ArrayList<>(teams)) {
                if (!(Boolean) team.getMethod("isPartyTeam").invoke(t)) continue;
                try {
                    close(server, manager, team, t);
                    closed++;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    NeoplexCore.LOGGER.error("Quest teams: could not close {}, so it stays", team.getMethod("getId").invoke(t), e);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            NeoplexCore.LOGGER.error("Quest teams: could not look through FTB Teams", e);
        }
        return closed;
    }

    @SuppressWarnings("unchecked")
    private static void close(MinecraftServer server, Object manager, Class<?> team, Object party) throws ReflectiveOperationException {
        UUID partyId = (UUID) team.getMethod("getId").invoke(party), owner = (UUID) team.getMethod("getOwner").invoke(party);
        List<UUID> members = new ArrayList<>((Set<UUID>) team.getMethod("getMembers").invoke(party));
        members.remove(owner);
        members.add(owner); // the owner can only leave last

        Object quests = Class.forName("dev.ftb.mods.ftbquests.quest.ServerQuestFile").getField("INSTANCE").get(null);
        if (quests == null) throw new IllegalStateException("the quest book isn't loaded");
        Class<?> data = Class.forName("dev.ftb.mods.ftbquests.quest.TeamData");
        Method dataOf = Class.forName("dev.ftb.mods.ftbquests.quest.BaseQuestFile").getMethod("getOrCreateTeamData", UUID.class);
        Method personal = Class.forName("dev.ftb.mods.ftbteams.api.TeamManager").getMethod("getPlayerTeamForPlayerID", UUID.class);
        Object shared = dataOf.invoke(quests, partyId);
        for (UUID member : members) { // every copy before anyone leaves
            Object own = ((java.util.Optional<?>) personal.invoke(manager, member)).orElseThrow(() -> new IllegalStateException("no quest book for " + member));
            Object ownData = dataOf.invoke(quests, (UUID) team.getMethod("getId").invoke(own));
            data.getMethod("mergeData", data).invoke(ownData, shared);
            ownClaims(data, ownData, partyId, member);
            data.getMethod("clearCachedProgress").invoke(ownData);
            data.getMethod("markDirty").invoke(ownData);
        }
        NeoplexCore.LOGGER.info("Quest teams: closing {} led by {}, members {}", partyId, owner, members);
        Method leave = Class.forName("dev.ftb.mods.ftbteams.data.PartyTeam").getMethod("leave", UUID.class);
        for (UUID member : members) {
            leave.invoke(party, member);
            Notify.notice(server, member, "Quest teams are gone. Your quest book kept your team's progress. To share land, make a team on the Your Team page of the Status tab.");
        }
    }

    /**
     * What the team claimed counts as claimed by this member. FTB Quests writes a team's claim down under no player (or
     * the team's own ID), where a member's quest book would show it as still to claim.
     */
    @SuppressWarnings("unchecked")
    private static void ownClaims(Class<?> data, Object ownData, UUID partyId, UUID member) throws ReflectiveOperationException {
        var field = data.getDeclaredField("claimedRewards");
        field.setAccessible(true);
        var claims = (java.util.Map<Object, Long>) field.get(ownData);
        Class<?> key = Class.forName("dev.ftb.mods.ftbquests.util.QuestKey");
        Method uuid = key.getMethod("uuid"), id = key.getMethod("id"), create = key.getMethod("create", UUID.class, long.class);
        for (var claim : List.copyOf(new java.util.HashMap<>(claims).entrySet())) {
            Object who = uuid.invoke(claim.getKey());
            if (who.equals(partyId) || who.equals(net.minecraft.Util.NIL_UUID)) claims.putIfAbsent(create.invoke(null, member, id.invoke(claim.getKey())), claim.getValue());
        }
    }

    private QuestTeams() {}
}

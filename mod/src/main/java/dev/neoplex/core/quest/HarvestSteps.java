package dev.neoplex.core.quest;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.neoplex.core.NeoplexCore;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The quest book's side of {@link QuestHarvest}. Only loaded when FTB Quests is installed. */
final class HarvestSteps {
    private static Map<Item, List<ItemTask>> steps = Map.of();

    public static void resetForNewWorld() { steps = Map.of(); }

    /** Reads the counting steps from the book and returns the items they ask for, or null if the book isn't loaded yet. */
    static Set<Item> read() {
        ServerQuestFile book = ServerQuestFile.INSTANCE;
        if (book == null) return null;
        Map<Item, List<ItemTask>> found = new HashMap<>();
        for (ItemTask t : book.collect(ItemTask.class))
            if (t.hasTag(QuestHarvest.TAG)) found.computeIfAbsent(t.getItemStack().getItem(), k -> new ArrayList<>()).add(t);
        steps = found;
        return found.keySet();
    }

    static void add(MinecraftServer server, UUID who, Map<Item, Integer> gathered) {
        try {
            ServerQuestFile book = ServerQuestFile.INSTANCE;
            var team = FTBTeamsAPI.api().getManager().getTeamForPlayerID(who);
            if (book == null || team.isEmpty()) return;
            TeamData data = book.getOrCreateTeamData(team.get());
            gathered.forEach((item, n) -> {
                for (ItemTask t : steps.getOrDefault(item, List.of())) if (!data.isCompleted(t)) data.addProgress(t, n);
            });
        } catch (RuntimeException | LinkageError e) {
            NeoplexCore.LOGGER.warn("Quest harvests: could not add to {}'s quest book", who, e);
        }
    }

    private HarvestSteps() {}
}

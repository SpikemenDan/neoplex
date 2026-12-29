package dev.neoplex.fixes.client;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObject;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.KillTask;
import dev.ftb.mods.ftbquests.quest.task.StatTask;
import dev.ftb.mods.ftbquests.quest.task.Task;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

/** Picks which quests the finder lists. Reads the player's own copy of the book, so it needs nothing from the server. */
final class QuestFinder {
    static final int MAX_FOUND = 80;

    /** One line in the list: a heading when quest is null. */
    record Row(Quest quest, String title, String line, String page, String status, int color) {
        static Row heading(String text) {
            return new Row(null, text, "", "", "", 0);
        }
    }

    private record Entry(Quest quest, String title, String page, String all) {
    }

    private static final int DONE = 0xFF4E7F24;
    private static final int LOCKED = 0xFF8A7B6C;
    private static final int GOING = 0xFFB03C14;

    private final TeamData team = ClientQuestFile.INSTANCE.selfTeamData;
    private final List<Entry> entries = new ArrayList<>();

    QuestFinder() {
        if (team == null) {
            return;
        }
        for (var chapter : ClientQuestFile.INSTANCE.getVisibleChapters(team)) {
            String page = chapter.getTitle().getString();
            for (Quest quest : chapter.getQuests()) {
                if (quest.isVisible(team) && quest.isSearchable(team)) {
                    String title = quest.getTitle().getString();
                    var all = new StringBuilder(title).append(' ').append(page).append(' ').append(quest.getSubtitle().getString());
                    quest.getTasks().forEach(t -> {
                        if (t instanceof ItemTask item) {
                            all.append(' ').append(item.getItemStack().getHoverName().getString());
                        }
                    });
                    entries.add(new Entry(quest, plain(title), page, plain(all.toString())));
                }
            }
        }
    }

    /** Lower case without accents or apostrophes, so "farmers delight" finds "Farmer's Delight". */
    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("[\\p{M}'’]", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    List<Row> search(String text) {
        String wanted = plain(text);
        if (wanted.isEmpty()) {
            return List.of();
        }
        String[] words = wanted.split(" ");
        return entries.stream().filter(e -> {
            for (String word : words) {
                if (!e.all.contains(word)) {
                    return false;
                }
            }
            return true;
        }).sorted(Comparator.comparingInt(e -> rank(e, wanted, words))).limit(MAX_FOUND).map(this::row).toList();
    }

    /** Best first: the same name, names that start with it, whole words in the name, then anything else. */
    private static int rank(Entry e, String wanted, String[] words) {
        if (e.title.equals(wanted)) {
            return 0;
        }
        if (e.title.startsWith(wanted)) {
            return 1;
        }
        if ((" " + e.title).contains(" " + wanted)) {
            return 2;
        }
        for (String word : words) {
            if (!e.title.contains(word)) {
                return 4;
            }
        }
        return 3;
    }

    List<Row> whatsNext() {
        List<Entry> going = new ArrayList<>();
        List<Entry> sets = new ArrayList<>();
        Map<String, List<Entry>> steps = new LinkedHashMap<>();
        Map<String, Long> nextGoals = nextGoals();
        for (Entry e : entries) {
            if (team.isCompleted(e.quest) || isLater(e.quest, nextGoals)) {
                continue;
            }
            if (team.areDependenciesComplete(e.quest)) {
                if (team.getRelativeProgress(e.quest) > 0) {
                    going.add(e);
                } else if (!e.quest.shouldHideDependentLines()) { // those are single collection items
                    steps.computeIfAbsent(e.page, p -> new ArrayList<>()).add(e);
                }
            } else if (isSet(e.quest) && count(e.quest)[0] > 0) {
                sets.add(e);
            }
        }
        going.sort(Comparator.comparingInt(e -> -team.getRelativeProgress(e.quest)));
        sets.sort(Comparator.comparingDouble(e -> -(double) count(e.quest)[0] / count(e.quest)[1]));

        List<Row> rows = new ArrayList<>();
        add(rows, "Keep Going", going, 4);
        List<Entry> fresh = new ArrayList<>();
        for (int turn = 0; turn < 3; turn++) { // the first page (Getting Started) gives three, then one from each page
            for (var page : steps.values()) {
                boolean first = page == steps.values().iterator().next();
                for (int i = 0; i < (first && turn == 0 ? 3 : 1) && !page.isEmpty(); i++) {
                    fresh.add(page.removeFirst());
                }
            }
        }
        add(rows, "Ready to Start", fresh, 16);
        add(rows, "Sets You're Collecting", sets, 4);
        return rows;
    }

    /** Walk 1,000, walk 5,000 and so on count the same thing. This finds the smallest unfinished goal of each. */
    private Map<String, Long> nextGoals() {
        Map<String, Long> goals = new HashMap<>();
        for (Entry e : entries) {
            String counted = counted(e.quest);
            if (counted != null && !team.isCompleted(e.quest)) {
                goals.merge(counted, goal(e.quest), Math::min);
            }
        }
        return goals;
    }

    /** Bigger goals wait for the smaller one, and statistics, which fill by themselves, wait until they're a quarter done. */
    private boolean isLater(Quest quest, Map<String, Long> nextGoals) {
        String counted = counted(quest);
        return counted != null && (goal(quest) > nextGoals.get(counted)
                || counted.startsWith("stat") && team.getRelativeProgress(quest) < 25);
    }

    private static long goal(Quest quest) {
        return quest.getTasksAsList().getFirst().getMaxProgress();
    }

    /** What a quest with a single statistic or kill goal counts, or null for any other quest. */
    private static String counted(Quest quest) {
        if (quest.getTasks().size() != 1) {
            return null;
        }
        Task task = quest.getTasksAsList().getFirst();
        if (!(task instanceof StatTask || task instanceof KillTask)) {
            return null;
        }
        CompoundTag data = new CompoundTag();
        task.writeData(data, Minecraft.getInstance().level.registryAccess());
        return task instanceof StatTask ? "stat " + data.getString("stat")
                : "kill " + data.getString("entity") + data.getString("entityTypeTag");
    }

    private void add(List<Row> rows, String heading, List<Entry> from, int most) {
        if (!from.isEmpty()) {
            rows.add(Row.heading(heading));
            from.stream().limit(most).map(this::row).forEach(rows::add);
        }
    }

    /** A set's trophy needs every item in the set. */
    private static boolean isSet(Quest quest) {
        return quest.hasDependencies() && quest.streamDependencies().allMatch(d -> d instanceof Quest q && q.shouldHideDependentLines());
    }

    private int[] count(Quest set) {
        return new int[] {(int) set.streamDependencies().filter(team::isCompleted).count(), (int) set.streamDependencies().count()};
    }

    private Row row(Entry e) {
        Quest quest = e.quest;
        String line = quest.getSubtitle().getString();
        String status = "";
        int color = GOING;
        int percent = team.getRelativeProgress(quest);
        if (team.isCompleted(quest)) {
            status = "Done";
            color = DONE;
        } else if (isSet(quest)) {
            int[] have = count(quest);
            status = have[0] + " of " + have[1];
        } else if (!team.areDependenciesComplete(quest)) {
            status = "Locked";
            color = LOCKED;
            line = quest.streamDependencies().filter(d -> !team.isCompleted(d)).findFirst()
                    .map(QuestObject::getTitle).map(t -> "First finish " + t.getString()).orElse(line);
        } else if (percent > 0) {
            status = percent + "%";
        }
        return new Row(quest, quest.getTitle().getString(), line, e.page, status, color);
    }
}

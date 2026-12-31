package dev.neoplex.core.land;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.CommandEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What a team said lately, for the menu's Team Chat page. The messages themselves are Open Parties and Claims' /opm, sent and shown
 * in chat by it; this only remembers the last few until the server stops, each for the people who were on the team then.
 */
public final class TeamChat {
    private static final int KEPT = 30;

    public record Line(UUID from, String name, String text, long at, Set<UUID> readers) {}

    private static final Map<UUID, Deque<Line>> SAID = new HashMap<>(); // by team

    public static void onCommand(CommandEvent e) {
        var parsed = e.getParseResults();
        if (e.isCanceled() || !(parsed.getContext().getSource().getEntity() instanceof ServerPlayer p)) return;
        String typed = parsed.getReader().getString();
        if (typed.startsWith("/")) typed = typed.substring(1);
        String text = typed.startsWith("opm ") ? typed.substring(4) : typed.startsWith("oparties chat ") ? typed.substring(14) : null;
        var team = text == null || text.isBlank() || !parsed.getExceptions().isEmpty() ? null : Teams.of(p.server, p.getUUID());
        if (team == null) return;
        Set<UUID> readers = new HashSet<>();
        team.getMemberInfoStream().forEach(m -> readers.add(m.getUUID()));
        var said = SAID.computeIfAbsent(team.getId(), k -> new ArrayDeque<>());
        said.addFirst(new Line(p.getUUID(), p.getGameProfile().getName(), text.trim(), System.currentTimeMillis(), readers));
        if (said.size() > KEPT) said.removeLast();
    }

    /** The newest first. */
    public static List<Line> said(ServerPlayer p) {
        var team = Teams.of(p.server, p.getUUID());
        var said = team == null ? null : SAID.get(team.getId());
        return said == null ? List.of() : said.stream().filter(l -> l.readers.contains(p.getUUID())).toList();
    }

    public static void resetForNewWorld() { SAID.clear(); }

    private TeamChat() {}
}

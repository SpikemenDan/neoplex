package dev.neoplex.core.net;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.rules.PickList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/**
 * The list of players on every page that's about one of them. A page "place" shows {@link #rows}; typing in its search box
 * loads "place?bo". A pick runs a command or opens the next page, "place:" and the player's id, which reads it back with
 * {@link #get}. A page that also needs an amount puts a {@link Row#amount} box there, and one that needs more after that
 * gives the box a page to open instead of a command ("page:fine:ID:{}"). The command still does all the checking.
 */
final class PlayerPicker {
    /** Someone who has played here. */
    record Known(UUID id, String name, boolean online) {}

    /** How a player's row reads and what a click does. With no command it says why they can't be picked. */
    record Choice(String value, int color, String command) {}

    static boolean owns(String page, String base) { return page.equals(base) || page.startsWith(base + "?"); }

    /** Everyone but the viewer: those online, and with {@code offline} everyone else who has played here. {@code choose} may leave someone out with null. */
    static List<Row> rows(ServerPlayer p, String page, boolean offline, Function<Known, Choice> choose) {
        int at = page.indexOf('?');
        String base = at < 0 ? page : page.substring(0, at), typed = at < 0 ? "" : page.substring(at + 1);
        record Line(Known who, Choice choice) {}
        List<PickList.Entry<Line>> all = new ArrayList<>();
        for (Known k : everyone(p.server, offline)) {
            Choice c = k.id.equals(p.getUUID()) ? null : choose.apply(k);
            if (c != null) all.add(new PickList.Entry<>(new Line(k, c), k.name, offline ? k.online : !c.command.isEmpty()));
        }
        List<Row> rows = new ArrayList<>();
        if (all.isEmpty()) { rows.add(Row.note(offline ? "Nobody yet." : "Nobody else is online.")); return rows; }
        if (all.size() >= PickList.SEARCH_FROM || !typed.isEmpty()) rows.add(Row.input("Name", typed, "Search", MenuPayload.PAGE + base + "?{}"));
        var found = PickList.find(all, typed);
        for (Line l : found.shown())
            rows.add(l.choice.command.isEmpty() ? Row.row("minecraft:player_head", l.who.name, l.choice.value, l.choice.color)
                    : Row.link("minecraft:player_head", l.who.name, l.choice.value, l.choice.color, l.choice.command));
        if (found.shown().isEmpty()) rows.add(Row.note("Nobody by that name."));
        if (found.more() > 0) rows.add(Row.note("And " + found.more() + " more."));
        return rows;
    }

    /** The player a page is about, from the id in its name. Null if there's no such player. */
    static Known get(MinecraftServer server, String id) {
        UUID who;
        try { who = UUID.fromString(id); } catch (IllegalArgumentException e) { return null; }
        ServerPlayer online = server.getPlayerList().getPlayer(who);
        if (online != null) return new Known(who, online.getGameProfile().getName(), true);
        var r = PPData.get(server).players.get(who); // not player(who), which would make a record for a made-up id
        return r == null || r.lastName == null || r.lastName.isEmpty() ? null : new Known(who, r.lastName, false);
    }

    private static List<Known> everyone(MinecraftServer server, boolean offline) {
        List<Known> out = new ArrayList<>();
        for (ServerPlayer o : server.getPlayerList().getPlayers()) out.add(new Known(o.getUUID(), o.getGameProfile().getName(), true));
        if (offline) PPData.get(server).players.forEach((id, r) -> {
            if (r.lastName != null && !r.lastName.isEmpty() && server.getPlayerList().getPlayer(id) == null) out.add(new Known(id, r.lastName, false));
        });
        return out;
    }

    private PlayerPicker() {}
}

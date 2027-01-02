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
public final class PlayerPicker {
    /** Someone who has played here. */
    public record Known(UUID id, String name, boolean online) {}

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

    /** Everyone on the server whitelist (falling back to everyone who has played here if whitelist is empty). */
    static List<Row> whitelistRows(ServerPlayer p, String page, Function<Known, Choice> choose) {
        int at = page.indexOf('?');
        String base = at < 0 ? page : page.substring(0, at), typed = at < 0 ? "" : page.substring(at + 1);
        record Line(Known who, Choice choice) {}
        List<PickList.Entry<Line>> all = new ArrayList<>();
        for (Known k : whitelisted(p.server)) {
            Choice c = k.id.equals(p.getUUID()) ? null : choose.apply(k);
            if (c != null) all.add(new PickList.Entry<>(new Line(k, c), k.name, k.online));
        }
        List<Row> rows = new ArrayList<>();
        if (all.isEmpty()) { rows.add(Row.note("Nobody on the whitelist yet.")); return rows; }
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
        if (r != null && r.lastName != null && !r.lastName.isEmpty()) return new Known(who, r.lastName, false);
        var cache = server.getProfileCache();
        if (cache != null) {
            var opt = cache.get(who);
            if (opt.isPresent() && opt.get().getName() != null && !opt.get().getName().isEmpty())
                return new Known(who, opt.get().getName(), false);
        }
        return null;
    }

    /** Whitelisted players (online + offline), falling back to known players if the whitelist is empty. */
    public static List<Known> whitelisted(MinecraftServer server) {
        List<Known> out = new ArrayList<>();
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        var wl = server.getPlayerList().getWhiteList();
        var cache = server.getProfileCache();
        String[] names = wl.getUserList();
        if (names.length == 0) return everyone(server, true);
        for (String name : names) {
            if (name == null || name.isEmpty()) continue;
            ServerPlayer online = server.getPlayerList().getPlayerByName(name);
            if (online != null) {
                if (seen.add(online.getUUID())) out.add(new Known(online.getUUID(), online.getGameProfile().getName(), true));
                continue;
            }
            if (cache != null) {
                var opt = cache.get(name);
                if (opt.isPresent() && seen.add(opt.get().getId())) {
                    out.add(new Known(opt.get().getId(), opt.get().getName(), false));
                    continue;
                }
            }
            for (var e : PPData.get(server).players.entrySet()) {
                if (name.equalsIgnoreCase(e.getValue().lastName) && seen.add(e.getKey())) {
                    out.add(new Known(e.getKey(), e.getValue().lastName, false));
                    break;
                }
            }
        }
        return out;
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

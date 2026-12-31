package dev.neoplex.core.net;

import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.land.Lands;
import dev.neoplex.core.land.Lands.Land;
import dev.neoplex.core.land.Lands.Offer;
import dev.neoplex.core.land.Plots;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/**
 * The Your Land pages of the Land tab: "lands" lists a player's lands, "lands:ID" is one of them, "split" says where the
 * chunks picked on the map go, and "give:ID" (or "give:all") picks who gets a land.
 */
final class LandsMenu {
    private static final String LANDS = "lands", SPLIT = "split", GIVE = "give:";

    static boolean owns(String page) { return page.equals(LANDS) || page.startsWith(LANDS + ":") || page.equals(SPLIT) || page.startsWith(GIVE); }

    /** The tiles under the map. */
    static void links(List<Row> rows, ServerPlayer p, int owned, int picked) {
        var offers = Lands.offers(p.getUUID());
        String asks = offers.isEmpty() ? null : name(p, offers.get(0));
        if (picked > 0) rows.add(Row.link("minecraft:shears", "Split Off", "", GREY, MenuPayload.PAGE + SPLIT));
        else if (owned > 0 || asks != null) rows.add(Row.link("minecraft:name_tag", "Your Land", asks != null ? "From " + asks : "", CORAL, MenuPayload.PAGE + LANDS));
    }

    static List<Row> rows(ServerPlayer p, String page) {
        List<Land> lands = Lands.of(p.server, p.getUUID());
        if (page.equals(SPLIT) && !Plots.PICKED.getOrDefault(p.getUUID(), List.of()).isEmpty()) return split(p, lands);
        if (page.startsWith(GIVE)) {
            String base = page.split("\\?", 2)[0], what = base.substring(GIVE.length());
            Land one = land(lands, what);
            if (one != null || what.equals(Lands.ALL) && !lands.isEmpty()) return give(p, page, lands, one, what);
        }
        Land open = page.startsWith(LANDS + ":") ? land(lands, page.substring(LANDS.length() + 1)) : null;
        return open != null && lands.size() > 1 ? one(p, open, lands) : all(p, lands);
    }

    private static Land land(List<Land> lands, String id) { return lands.stream().filter(l -> l.id().equals(id)).findFirst().orElse(null); }

    private static List<Row> all(ServerPlayer p, List<Land> lands) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Land", ""));
        rows.add(Row.section("Your Land"));
        for (Offer o : Lands.offers(p.getUUID())) {
            String who = name(p, o);
            if (who == null) continue;
            long fee = Lands.dailyFee(p.server, p.getUUID(), o.chunks());
            rows.add(Row.section("From " + who));
            rows.add(Row.row("minecraft:filled_map", Lands.called(p.server, o), count(o.chunks()), WHITE));
            rows.add(Row.button("Take It", Row.confirm("Take " + who + "'s Land?", count(o.chunks()) + (o.chunks() == 1 ? " becomes" : " become") + " yours." + (fee > 0 ? " As a Drifter you pay " + Economies.fmt(fee) + " a day for it." : ""), "Take It", "land take " + who)));
            rows.add(Row.button("Decline", "land decline " + who));
        }
        if (lands.isEmpty() && rows.size() == 2) rows.add(Row.note("You don't own any land."));
        if (lands.isEmpty()) return rows;
        rows.add(Row.section(lands.size() == 1 ? "" : "Lands"));
        if (lands.size() == 1) name(rows, lands.get(0));
        else for (Land l : lands) rows.add(Row.link("minecraft:filled_map", l.name(), count(l.chunks()), GREY, MenuPayload.PAGE + LANDS + ":" + l.id()));
        away(rows, p, lands.size() == 1 ? "Give Away" : "Give Away All", lands.size() == 1 ? "Give Up" : "Give Up All", "All Your Land", Lands.ALL, lands.stream().mapToInt(Land::chunks).sum());
        return rows;
    }

    private static List<Row> one(ServerPlayer p, Land l, List<Land> lands) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Your Land", LANDS));
        rows.add(Row.section(l.name()));
        name(rows, l);
        away(rows, p, "Give Away", "Give Up", l.name(), l.id(), l.chunks());
        return rows;
    }

    private static void name(List<Row> rows, Land l) { rows.add(Row.input("Name", l.name(), "land rename " + l.id() + " {}")); }

    /** The two ways to part with land: to someone, or back to the wild. */
    private static void away(List<Row> rows, ServerPlayer p, String give, String up, String called, String what, int chunks) {
        long back = Lands.refund(p.server, p.getUUID(), what);
        Offer mine = Lands.offerFrom(p.getUUID());
        var to = mine == null || !mine.what().equals(what) ? null : p.server.getPlayerList().getPlayer(mine.to());
        rows.add(Row.section(""));
        rows.add(Row.link("minecraft:player_head", give, to == null ? "" : "Asked " + to.getGameProfile().getName(), CORAL, MenuPayload.PAGE + GIVE + what));
        rows.add(Row.link("minecraft:barrier", up, back > 0 ? Economies.fmt(back) + " Back" : "", GREY, Row.confirm("Give Up " + called + "?",
                count(chunks) + (chunks == 1 ? " becomes" : " become") + " Rogue Lands again, and anyone can claim " + (chunks == 1 ? "it. " : "them. ") + (back > 0 ? "You get " + Economies.fmt(back) + " back, half of what you paid." : "You get nothing back."),
                "Give It Up", "land giveup " + what)));
    }

    private static List<Row> give(ServerPlayer p, String page, List<Land> lands, Land one, String what) {
        String called = one != null && lands.size() > 1 ? one.name() : "All Your Land";
        int n = one != null ? one.chunks() : lands.stream().mapToInt(Land::chunks).sum();
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Back", one != null && lands.size() > 1 ? LANDS + ":" + what : LANDS));
        rows.add(Row.section("Give Away"));
        rows.addAll(PlayerPicker.rows(p, page, false, k -> new PlayerPicker.Choice("", WHITE, Row.confirm("Give " + k.name() + " " + called + "?",
                count(n) + (n == 1 ? " becomes" : " become") + " theirs once they take it, and you get nothing for " + (n == 1 ? "it." : "them."), "Give It to " + k.name(), "land give " + what + " " + k.name()))));
        return rows;
    }

    /** The picked chunks: a new land, or part of one that's there. */
    private static List<Row> split(ServerPlayer p, List<Land> lands) {
        List<long[]> picked = Plots.PICKED.get(p.getUUID());
        StringBuilder back = new StringBuilder();
        for (long[] c : picked) back.append(back.isEmpty() ? "s=" : ",").append(c[0]).append(',').append(c[1]);
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Land", back.toString()));
        rows.add(Row.section("Split Off " + count(Plots.owned(p, picked).size())));
        rows.add(Row.section("New Land"));
        rows.add(Row.input("Name", "", "Split Off", "land split picked {}"));
        if (lands.size() > 1) rows.add(Row.section("Or Add to One"));
        if (lands.size() > 1) for (Land l : lands) rows.add(Row.link("minecraft:filled_map", l.name(), count(l.chunks()), GREY, "land join picked " + l.id()));
        return rows;
    }

    /** Who's offering, or null when they left. */
    private static String name(ServerPlayer p, Offer o) {
        var from = p.server.getPlayerList().getPlayer(o.from());
        return from == null ? null : from.getGameProfile().getName();
    }

    private static String count(int n) { return n + (n == 1 ? " chunk" : " chunks"); }

    private LandsMenu() {}
}

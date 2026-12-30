package dev.neoplex.core.net;

import dev.neoplex.core.land.LandAccess;
import dev.neoplex.core.land.LandAccess.Listed;
import dev.neoplex.core.land.LandAccess.What;
import dev.neoplex.core.rules.LandLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/**
 * The Who Can Use Your Land pages of the Land tab: "access" lists what people can do and who may, "access:chests" is the
 * same page with the choices for chests open, and "access:friends" and "access:blocked" are the two lists.
 */
final class AccessMenu {
    static final String PAGE = "access";

    static boolean owns(String page) { return page.equals(PAGE) || page.startsWith(PAGE + ":"); }

    /** The row on the Land page that opens it. */
    static Row link(ServerPlayer p) {
        return Row.link("minecraft:iron_door", "Land Access", name(LandAccess.level(p.server, p.getUUID(), What.BUILD)), GREY, MenuPayload.PAGE + PAGE);
    }

    static List<Row> rows(ServerPlayer p, String page) {
        String open = page.equals(PAGE) ? "" : page.substring(PAGE.length() + 1);
        if (open.equals("friends")) return list(LandAccess.friends(p.server, p.getUUID()), "Friends", "friend", "Add Friend", "Remove");
        if (open.equals("blocked")) return list(LandAccess.blocked(p.server, p.getUUID()), "Blocked", "block", "Block", "Unblock");

        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Land", ""));
        rows.add(Row.section("Who Can Use Your Land"));
        LandLevel build = LandAccess.level(p.server, p.getUUID(), What.BUILD);
        for (What w : What.values()) {
            LandLevel now = LandAccess.effective(p.server, p.getUUID(), w);
            List<LandLevel> choices = LandLevel.from(w == What.BUILD || build == null ? LandLevel.ONLY_ME : build);
            if (choices.size() < 2) { rows.add(Row.row(w.icon, w.label, name(now), color(now))); continue; } // everyone can build, so everyone can do this
            boolean isOpen = open.equals(w.word);
            rows.add(Row.link(w.icon, w.label, name(now), color(now), MenuPayload.PAGE + PAGE + (isOpen ? "" : ":" + w.word)));
            if (!isOpen) continue;
            for (LandLevel l : choices) {
                String set = "land access " + w.word + " " + l.word;
                if (w == What.BUILD && l == LandLevel.EVERYONE && now != l)
                    set = Row.confirm("Let Everyone Build?", "Anyone could break your land and take what's on it.", "Let Everyone", set);
                boolean on = l == now || now == LandLevel.FRIENDS && l == LandLevel.TEAM; // friends always include the team
                rows.add(new Row(MenuPayload.BUTTON, l == LandLevel.EVERYONE ? MenuPayload.APART : "", (on ? "\u2022 " : "") + l.label, "", 0, set));
            }
        }
        rows.add(Row.section("Players"));
        int friends = LandAccess.friends(p.server, p.getUUID()).size(), blocked = LandAccess.blocked(p.server, p.getUUID()).size();
        rows.add(Row.link("minecraft:poppy", "Friends", friends == 0 ? "None" : "" + friends, GREY, MenuPayload.PAGE + PAGE + ":friends"));
        rows.add(Row.link("minecraft:barrier", "Blocked", blocked == 0 ? "None" : "" + blocked, blocked == 0 ? GREY : CORAL, MenuPayload.PAGE + PAGE + ":blocked"));
        return rows;
    }

    private static List<Row> list(List<Listed> players, String title, String command, String add, String remove) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Land Access", PAGE));
        rows.add(Row.section(title));
        for (Listed l : players) rows.add(Row.link("minecraft:player_head", l.name(), remove, GREY, "land " + command + " remove " + l.name()));
        rows.add(Row.input("Player Name", "", add, "land " + command + " add {}"));
        return rows;
    }

    private static String name(LandLevel l) { return l == null ? "Custom" : l.label; }

    private static int color(LandLevel l) { return l == LandLevel.EVERYONE ? CORAL : l == LandLevel.ONLY_ME ? GREY : GREEN; }

    private AccessMenu() {}
}

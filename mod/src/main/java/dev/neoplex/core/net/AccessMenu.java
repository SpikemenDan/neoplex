package dev.neoplex.core.net;

import dev.neoplex.core.land.LandAccess;
import dev.neoplex.core.land.LandAccess.Listed;
import dev.neoplex.core.land.LandAccess.What;
import dev.neoplex.core.land.Outskirts;
import dev.neoplex.core.rules.LandLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/**
 * The Land Access pages of the Land tab: "access" lists what people can do and who may, "access:chests" is the same page
 * with the choices for chests open, and "access:friends" and "access:blocked" are the two lists. "govaccess" is the same
 * for government land, for the officials who can buy it.
 */
final class AccessMenu {
    private static final String OWN = "access", GOV = "govaccess";

    static boolean owns(String page) { return is(page, OWN) || is(page, GOV); }

    private static boolean is(String page, String base) { return page.equals(base) || page.startsWith(base + ":"); }

    /** The rows on the Land page that open them. */
    static void links(List<Row> rows, ServerPlayer p, boolean ownsLand) {
        if (ownsLand) rows.add(Row.link("minecraft:iron_door", "Land Access", name(p.getUUID(), LandAccess.level(p.server, p.getUUID(), What.BUILD)), GREY, MenuPayload.PAGE + OWN));
        if (Outskirts.speaksFor(p, true) != null) rows.add(Row.link("minecraft:lectern", "Government Land", "", GREY, MenuPayload.PAGE + GOV));
    }

    static List<Row> rows(ServerPlayer p, String page) {
        boolean gov = is(page, GOV);
        String base = gov ? GOV : OWN, command = gov ? "land government " : "land ";
        UUID owner = Outskirts.speaksFor(p, gov);
        List<Row> rows = new ArrayList<>();
        if (owner == null) { // lost the role with the page open
            rows.add(Row.back("Land", ""));
            return rows;
        }
        String open = page.equals(base) ? "" : page.substring(base.length() + 1);
        if (open.equals("friends") || open.startsWith("friends:add")) {
            if (open.startsWith("friends:add")) return pick(p, open.substring("friends:".length()), LandAccess.friends(p.server, owner), gov, base, "Add Friend", base + ":friends", command + "friend add ");
            return list(LandAccess.friends(p.server, owner), gov, base, "Friends & Allies", base + ":friends:add", command + "friend", "Add Friend", "Remove");
        }
        if (open.equals("blocked") || open.startsWith("blocked:add")) {
            if (open.startsWith("blocked:add")) return pick(p, open.substring("blocked:".length()), LandAccess.blocked(p.server, owner), gov, base, "Block Player", base + ":blocked", command + "block add ");
            return list(LandAccess.blocked(p.server, owner), gov, base, "Blocked", base + ":blocked:add", command + "block", "Block Player", "Unblock");
        }

        rows.add(Row.back("Land", ""));
        rows.add(Row.section(gov ? "Who Can Use Government Land" : "Who Can Use Your Land"));
        LandLevel build = LandAccess.level(p.server, owner, What.BUILD);
        for (What w : What.values()) {
            LandLevel now = LandAccess.effective(p.server, owner, w);
            List<LandLevel> choices = LandAccess.choices(owner, w, build);
            if (choices.size() < 2) { rows.add(Row.row(w.icon, w.label, name(owner, now), color(now))); continue; } // everyone can build, so everyone can do this
            boolean isOpen = open.equals(w.word);
            rows.add(Row.link(w.icon, w.label, name(owner, now), color(now), MenuPayload.PAGE + base + (isOpen ? "" : ":" + w.word)));
            if (!isOpen) continue;
            for (LandLevel l : choices) {
                String set = command + "access " + w.word + " " + LandAccess.word(gov, l);
                if (w == What.BUILD && l == LandLevel.EVERYONE && now != l)
                    set = Row.confirm("Let Everyone Build?", "Anyone could break your land and take what's on it.", "Let Everyone", set);
                boolean on = l == now || now == LandLevel.FRIENDS && l == (gov ? LandLevel.ONLY_ME : LandLevel.TEAM); // friends always include the team, or the staff
                rows.add(new Row(MenuPayload.BUTTON, l == LandLevel.EVERYONE ? MenuPayload.APART : "", (on ? "\u2022 " : "") + LandAccess.label(owner, l), "", 0, set));
            }
            if (gov && (w == What.BUILD || w == What.CHESTS)) rows.add(Row.note("Government buildings stay closed."));
        }
        rows.add(Row.section("Players"));
        int friends = LandAccess.friends(p.server, owner).size(), blocked = LandAccess.blocked(p.server, owner).size();
        rows.add(Row.link("minecraft:poppy", "Friends & Allies", friends == 0 ? "Team & Allies" : friends + " + Team & Allies", GREY, MenuPayload.PAGE + base + ":friends"));
        rows.add(Row.link("minecraft:barrier", "Blocked", blocked == 0 ? "None" : "" + blocked, blocked == 0 ? GREY : CORAL, MenuPayload.PAGE + base + ":blocked"));
        return rows;
    }

    private static List<Row> list(List<Listed> players, boolean gov, String base, String title, String addPage, String command, String add, String remove) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back(gov ? "Government Land" : "Land Access", base));
        rows.add(Row.section(title));
        if (!gov && title.startsWith("Friends")) rows.add(Row.note("Your team and its allies are always included here automatically."));
        for (Listed l : players) rows.add(Row.link("minecraft:player_head", l.name(), remove, GREY, command + " remove " + l.name()));
        rows.add(Row.action(add, MenuPayload.PAGE + addPage));
        return rows;
    }

    private static List<Row> pick(ServerPlayer p, String sub, List<Listed> existing, boolean gov, String base, String title, String backPage, String commandPrefix) {
        java.util.Set<UUID> have = new java.util.HashSet<>();
        for (Listed l : existing) have.add(l.id());
        List<Row> rows = new ArrayList<>();
        rows.add(Row.back("Back", backPage));
        rows.add(Row.section(title));
        String fullPage = base + ":" + (backPage.endsWith(":friends") ? "friends:" : "blocked:") + sub;
        rows.addAll(PlayerPicker.whitelistRows(p, fullPage, k -> have.contains(k.id()) ? null
                : new PlayerPicker.Choice(k.online() ? "Online" : "Offline", k.online() ? GREEN : GREY, commandPrefix + k.name())));
        return rows;
    }

    private static String name(UUID owner, LandLevel l) { return l == null ? "Custom" : LandAccess.label(owner, l); }

    private static int color(LandLevel l) { return l == LandLevel.EVERYONE ? CORAL : l == LandLevel.ONLY_ME ? GREY : GREEN; }

    private AccessMenu() {}
}

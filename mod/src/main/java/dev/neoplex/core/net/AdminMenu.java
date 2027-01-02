package dev.neoplex.core.net;

import dev.neoplex.core.Config;
import dev.neoplex.core.ConfigCommands;
import dev.neoplex.core.bank.BankService;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.land.LandRules;
import dev.neoplex.core.rules.StatusService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

import static dev.neoplex.core.net.MenuData.*;
import static dev.neoplex.core.net.MenuPayload.Row;

/** The Admin tab (operators only): the settings people change most, every other setting, and a page to change one. */
final class AdminMenu {
    /** setting, friendly name, unit, icon, what it does */
    static final String[][] COMMON = {
            {"deathCountsContainers", "Count What's Inside Bags", "", "minecraft:shulker_box", "Whether the death cost also counts what's inside backpacks, shulker boxes, sacks and bundles. Off, they count only as the empty item."},
            {"deathCashPercent", "Death Cost: Cash", "% of their cash", "numismatics:cog", "What a Settler pays when they die, as a share of the coins they carry: the purse, loose coins and coins in bags. The bank pays, even below zero."},
            {"deathCarriedPercent", "Death Cost: Items", "% of their items", "minecraft:bone", "What a Settler pays when they die, as a share of the items they carry. The bank pays, even below zero."},
            {"protectionDailyFee", "Insurance per Day", " Plex", "minecraft:totem_of_undying", "What insurance costs a Settler for each day they play."},
            {"protectionJoinDays", "Insurance Join Fee", " days of fees", "minecraft:totem_of_undying", "Becoming a Settler costs this many days of insurance up front."},
            {"basePrice", "Land Base Price", " Plex", "minecraft:grass_block", "What a player's first chunk costs."},
            {"percentPerOwnedChunk", "Land Price Rise per Chunk", "%", "minecraft:grass_block", "How much more each chunk costs for every chunk the buyer already owns."},
            {"donationRefund", "Land Refund", " of the price", "minecraft:grass_block", "How much of the price comes back when someone gives up a chunk."},
            {"outskirtsSettler", "Outskirts Around Settler Land", " chunks", "minecraft:fern", "How far the Outskirts reach around a Settler's land. 0 turns them off."},
            {"outskirtsGovernment", "Outskirts Around Government Land", " chunks", "minecraft:fern", "How far the Outskirts reach around government land. 0 turns them off."},
            {"plundererDailyFeePerChunk", "Drifter Land Fee per Day", " Plex a chunk", "minecraft:grass_block", "What a Drifter pays each day for every chunk they own."},
            {"govLandPrice", "Government Land Price", " Plex", "minecraft:iron_pickaxe", "What the government pays for each chunk it buys."},
            {"killReward", "Daily Bounty Reward", " Plex", "minecraft:iron_sword", "What the Mainland pays for killing the daily bounty target."},
            {"mainlandPriceShare", "Mainland Pays", " of the market price", "minecraft:oak_boat", "What the Mainland pays for shipped goods, compared with the market price."},
            {"haulPayMin", "Crew Pay, Lowest", " of a shipment", "minecraft:oak_boat", "The smallest share of a shipment's value that its crew can earn."},
            {"haulPayMax", "Crew Pay, Highest", " of a shipment", "minecraft:oak_boat", "The largest share of a shipment's value that its crew can earn."},
            {"questsPerPlayer", "Own Quest Book for Everyone", "", "minecraft:writable_book", "On, nobody can make a quest team, so every player finishes and is paid for quests on their own. Land parties aren't affected."},
            {"questMoney", "Quest Money", "", "minecraft:book", "Whether finishing quests pays Plex into the player's bank."}};

    /** The groups on the Admin tab: name, icon, and the settings in it. */
    static final String[][] GROUPS = {
            {"Death and Insurance", "minecraft:totem_of_undying", "deathCashPercent", "deathCarriedPercent", "deathCountsContainers", "protectionDailyFee", "protectionJoinDays"},
            {"Land", "minecraft:grass_block", "basePrice", "percentPerOwnedChunk", "donationRefund", "plundererDailyFeePerChunk", "govLandPrice", "outskirtsSettler", "outskirtsGovernment"},
            {"Trade and Bounties", "minecraft:oak_boat", "mainlandPriceShare", "haulPayMin", "haulPayMax", "killReward", "contractsEnabled", "shippingAcceptPackages", "marketCreateLogistics"},
            {"Mobs and Safe Zones", "minecraft:zombie_head", "safeZoneHostileMobs", "surfaceBalance", "deepCaveY", "deepSharePercent"},
            {"Quests", "minecraft:writable_book", "questMoney", "questsPerPlayer"}};

    static List<Row> rows(ServerPlayer p, String page) {
        if (page.equals("all")) return all();
        if (page.equals("tools")) return tools(p);
        if (PlayerPicker.owns(page, "tools:player") || page.startsWith("tools:player:")) return toolsPlayer(p, page);
        if (page.startsWith("tools:role:")) return toolsRole(p, page);
        if (page.equals(ShipMenu.PORTS)) return ShipMenu.ports(p);
        for (String[] g : GROUPS) if (page.equals("group:" + g[0])) return group(g);
        if (page.startsWith("set:")) return setting(page.substring(4));
        List<Row> a = new ArrayList<>();
        a.add(Row.heading("Admin", "", GREY));
        for (String[] g : GROUPS) a.add(Row.link(g[1], g[0], "", GREY, MenuPayload.PAGE + "group:" + g[0]));
        a.add(Row.section(""));
        a.add(Row.link("minecraft:iron_pickaxe", "Tools", "Actions & Players", GREY, MenuPayload.PAGE + "tools"));
        a.add(Row.link("minecraft:oak_boat", "Trade Ports", String.valueOf(dev.neoplex.core.market.Shipping.ports(p.server).size()), GREY, MenuPayload.PAGE + ShipMenu.PORTS));
        a.add(Row.link("minecraft:compass", "All Settings", String.valueOf(ConfigCommands.all().size()), GREY, MenuPayload.PAGE + "all"));
        a.add(Row.note("Changes work right away for everyone."));
        return a;
    }

    static List<Row> tools(ServerPlayer p) {
        List<Row> a = new ArrayList<>();
        a.add(Row.back("Admin", ""));
        a.add(Row.heading("Tools", "", WHITE));
        a.add(Row.section("Players"));
        a.add(Row.link("minecraft:player_head", "Player Tools", "Status, Debt, Pay, Warrants, Roles", GREY, MenuPayload.PAGE + "tools:player"));
        a.add(Row.section("Economy & World"));
        a.add(Row.button("Recompute Base Values", Row.confirm("Recompute Base Values?", "Recalculates every item's base value from config and recipes.", "Recompute", "ppadmin values recompute")));
        a.add(Row.button("Bill Drifter Land Fees", Row.confirm("Bill Drifter Land Fees?", "Charges daily Drifter land fees right now.", "Bill Now", "ppadmin landfee bill")));
        a.add(Row.button("Run Economy Day", Row.confirm("Run Economy Day?", "Processes a daily economy tick right now.", "Run", "ppadmin econday")));
        a.add(Row.button("Recompute Price Index", "ppadmin index"));
        a.add(Row.section("Bounties"));
        a.add(Row.button("Start Random Bounty", Row.confirm("Start a Random Daily Bounty?", "Picks a recently active whitelisted player at random and announces it.", "Start", "ppadmin bounty start")));
        a.add(Row.button("Clear Daily Bounty", Row.confirm("Clear the Daily Bounty?", "Ends the active daily bounty without paying a reward.", "Clear", "ppadmin bounty clear")));
        a.add(Row.section("Mobs & Safe Zones"));
        a.add(Row.note(dev.neoplex.core.rules.MobSpawnBalance.report(p.server)));
        boolean szMobs = Config.SAFE_ZONE_HOSTILE_MOBS.get();
        a.add(Row.button(szMobs ? "Turn Off Safe Zone Hostile Mobs" : "Turn On Safe Zone Hostile Mobs",
                Row.confirm((szMobs ? "Turn Off" : "Turn On") + " Hostile Mobs in Safe Zones?",
                        "Updates every claim on the server right away. Creeper and enderman block griefing stays blocked.",
                        szMobs ? "Turn Off" : "Turn On", "ppadmin mobs safezone " + (szMobs ? "off" : "on"))));
        if (p.server.isDedicatedServer()) {
            a.add(Row.section("Server Update"));
            if (dev.neoplex.core.server.ServerUpdate.isActive()) {
                String span = dev.neoplex.core.rules.UpdateCountdown.formatSeconds(dev.neoplex.core.server.ServerUpdate.remaining());
                String by = dev.neoplex.core.server.ServerUpdate.scheduledBy();
                a.add(Row.note("Update restart scheduled in " + span + (by.isEmpty() ? "" : " (by " + by + ")") + "."));
                a.add(Row.button("Cancel Scheduled Update", "update cancel"));
            } else {
                a.add(Row.button("Restart & Update (60s)", Row.confirm("Restart & Update in 60s?",
                        "Warns online players, cleanly stops the server, and lets Neoplex Server pull the latest update.", "Schedule 60s", "update 60")));
                a.add(Row.button("Restart & Update Now", Row.confirm("Restart & Update Now?",
                        "Stops the server immediately to install the latest Neoplex update.", "Restart Now", "update now")));
            }
        }
        a.add(Row.section("Diagnostics"));
        a.add(Row.button("Nearest Mob Owner", "ppadmin owner"));
        a.add(Row.button("Show Performance Stats", "ppadmin perf"));
        a.add(Row.button("Reset Performance Stats", Row.confirm("Reset Performance Stats?", "Clears accumulated Neoplex Core timing samples.", "Reset", "ppadmin perf reset")));
        return a;
    }

    static List<Row> toolsPlayer(ServerPlayer p, String page) {
        String prefix = "tools:player:";
        var who = page.startsWith(prefix) ? PlayerPicker.get(p.server, page.substring(prefix.length())) : null;
        if (who == null || !who.online()) {
            List<Row> a = new ArrayList<>();
            a.add(Row.back("Tools", "tools"));
            a.add(Row.section("Player Tools"));
            a.addAll(PlayerPicker.rows(p, page.startsWith(prefix) ? "tools:player" : page, false,
                    k -> new PlayerPicker.Choice(StatusService.status(p.server, k.id()).pretty(), GREY, MenuPayload.PAGE + prefix + k.id())));
            return a;
        }
        String name = who.name();
        var status = StatusService.status(p.server, who.id());
        long bank = BankService.balance(p.server, who.id());
        Role role = Government.roleOf(p.server, who.id());
        List<Row> a = new ArrayList<>();
        a.add(Row.back("Players", "tools:player"));
        a.add(Row.heading(name, status.pretty(), WHITE));
        a.add(Row.section("Status"));
        a.add(Row.button("Set Settler", Row.confirm("Make " + name + " a Settler?", "Changes their status immediately.", "Set Settler", "ppadmin setstatus " + name + " settler")));
        a.add(Row.button("Set Drifter", Row.confirm("Make " + name + " a Drifter?", "Changes their status immediately.", "Set Drifter", "ppadmin setstatus " + name + " drifter")));
        a.add(Row.section("Bank & Debt"));
        a.add(Row.row(COIN, "Bank", Economies.fmt(bank), bank < 0 ? RED : WHITE));
        a.add(Row.amount("Set Debt", 0, "Set", Row.confirm("Set " + name + "'s Debt to {} Plex?", "Sets how far below zero their bank is.", "Set Debt", "ppadmin debt " + name + " {}")));
        a.add(Row.button("Clear Debt", Row.confirm("Clear " + name + "'s Debt?", "Brings their bank up to 0 Plex.", "Clear Debt", "ppadmin debt " + name + " 0")));
        a.add(Row.amount("Pay from Treasury", 0, "Pay", Row.confirm("Pay " + name + " {} Plex?", "Paid from the treasury into their bank.", "Pay", "ppadmin pay " + name + " {}")));
        a.add(Row.section("Bounty"));
        a.add(Row.button("Start Bounty on " + name, Row.confirm("Start a Daily Bounty on " + name + "?", "Announces the bounty to everyone online.", "Start Bounty", "ppadmin bounty start " + name)));
        a.add(Row.section("Land Warrants"));
        if (Config.PLUNDERER_LAND_NEEDS_WARRANT.get())
            a.add(Row.amount("Drifter Land Chunks", Math.max(0, LandRules.warrantChunksLeft(p.server, who.id(), LandRules.LAND_WARRANT)), "Set", "ppadmin warrant " + name + " land {}"));
        for (String dim : Config.WARRANT_DIMENSIONS.get()) {
            String label = switch (dim) { case "minecraft:the_nether" -> "Nether Chunks"; case "minecraft:the_end" -> "End Chunks"; default -> dim.substring(dim.indexOf(':') + 1).replace('_', ' '); };
            a.add(Row.amount(label, Math.max(0, LandRules.warrantChunksLeft(p.server, who.id(), dim)), "Set", "ppadmin warrant " + name + " " + dim + " {}"));
        }
        a.add(Row.section("Government Role"));
        a.add(Row.link("minecraft:golden_helmet", "Role", role == null ? "None" : role.pretty, role == null ? GREY : WHITE, MenuPayload.PAGE + "tools:role:" + who.id()));
        return a;
    }

    static List<Row> toolsRole(ServerPlayer p, String page) {
        var who = PlayerPicker.get(p.server, page.substring("tools:role:".length()));
        if (who == null) return toolsPlayer(p, "tools:player");
        String name = who.name();
        Role cur = Government.roleOf(p.server, who.id());
        List<Row> a = new ArrayList<>();
        a.add(Row.back(name, "tools:player:" + who.id()));
        a.add(Row.heading("Role for " + name, cur == null ? "None" : cur.pretty, WHITE));
        for (Role r : Role.values()) {
            boolean now = r == cur;
            a.add(Row.link("minecraft:golden_helmet", r.pretty, now ? "Current" : "", now ? GREEN : GREY,
                    now ? "" : Row.confirm("Make " + name + " " + r.pretty + "?", "Assigns the " + r.pretty + " role immediately.", "Assign", "ppadmin role set " + r.name().toLowerCase() + " " + name)));
        }
        if (cur != null) a.add(Row.button("Remove Role", Row.confirm("Remove " + name + "'s Role?", "They will no longer hold " + cur.pretty + ".", "Remove", "ppadmin role clear " + name)));
        return a;
    }

    static List<Row> group(String[] g) {
        List<Row> a = new ArrayList<>();
        a.add(Row.back("Admin", ""));
        a.add(Row.heading(g[0], "", WHITE));
        var all = ConfigCommands.all();
        for (int i = 2; i < g.length; i++)
            for (String[] c : COMMON)
                if (c[0].equals(g[i]) && all.get(c[0]) != null) a.add(Row.link(c[3], c[1], pretty(all.get(c[0]).get(), c[2]), WHITE, MenuPayload.PAGE + "set:" + c[0]));
        return a;
    }

    static List<Row> all() {
        List<Row> a = new ArrayList<>();
        a.add(Row.back("Admin", ""));
        a.add(Row.heading("All Settings", "", WHITE));
        for (var e : ConfigCommands.all().entrySet()) {
            String v = ConfigCommands.show(e.getValue().get());
            a.add(Row.link("", e.getKey(), v.length() > 28 ? v.substring(0, 26) + "…" : v, GREY, MenuPayload.PAGE + "set:" + e.getKey()));
        }
        return a;
    }

    @SuppressWarnings("unchecked")
    static List<Row> setting(String key) {
        List<Row> a = new ArrayList<>();
        String[] from = null;
        for (String[] g : GROUPS) if (List.of(g).subList(2, g.length).contains(key)) from = g;
        a.add(from == null ? Row.back("Admin", "") : Row.back(from[0], "group:" + from[0]));
        var cv = ConfigCommands.all().get(key);
        if (cv == null) { a.add(Row.note("No setting called " + key + ".")); return a; }
        String name = key, unit = "", about = null;
        for (String[] c : COMMON) if (c[0].equalsIgnoreCase(key)) { name = c[1]; unit = c[2]; about = c.length > 4 ? c[4] : null; }
        Object cur = cv.get();
        a.add(Row.heading(name, pretty(cur, unit), CORAL));
        ModConfigSpec.ValueSpec spec = (ModConfigSpec.ValueSpec) Config.SPEC.getSpec().get((List<String>) cv.getPath());
        if (about == null) about = comment(spec);
        if (about != null && !about.isEmpty()) a.add(Row.note(about));
        if (spec != null && spec.getDefault() != null) a.add(Row.row("minecraft:compass", "Default", pretty(spec.getDefault(), unit), GREY));
        if (spec != null && spec.getRange() != null) a.add(Row.row("minecraft:compass", "Allowed", spec.getRange().toString().replace("Range: ", "").replace(" ~ ", " to "), GREY));
        a.add(Row.row("minecraft:name_tag", "Setting", key, GREY));
        if (cur instanceof Boolean b) {
            a.add(Row.button(b ? "Turn Off" : "Turn On", Row.confirm((b ? "Turn Off " : "Turn On ") + name + "?",
                    "This changes it for everyone, right away.", b ? "Turn It Off" : "Turn It On", "ppadmin config set " + key + " " + !b)));
        } else if (cur instanceof List<?> list) {
            // Lists are long: shown here, changed one way only, so nothing gets cut short
            a.add(Row.section(list.size() + (list.size() == 1 ? " Entry" : " Entries")));
            int shown = 0;
            for (Object o : list) { if (shown++ == 40) { a.add(Row.note("… and " + (list.size() - 40) + " more.")); break; } a.add(Row.note(String.valueOf(o))); }
            a.add(Row.note("Lists are edited in the server's settings file (or by an operator in console)."));
        } else if (ConfigCommands.show(cur).length() > 120) {
            a.add(Row.note(ConfigCommands.show(cur)));
            a.add(Row.note("This value is too long to edit here. Change it in the server's settings file."));
        } else {
            a.add(Row.input("New Value", cur instanceof Double dd ? trim(dd) : ConfigCommands.show(cur), Row.confirm("Change " + name + "?",
                    "From " + (cur instanceof Double dd ? trim(dd) : ConfigCommands.show(cur)) + " to {}. This changes it for everyone, right away.", "Change It", "ppadmin config set " + key + " {}")));
        }
        return a;
    }

    private static String comment(ModConfigSpec.ValueSpec spec) {
        return spec == null || spec.getComment() == null ? null : spec.getComment().replace('\n', ' ').replaceAll("\\s*(Default|Range|Allowed Values):.*$", "").trim();
    }

    /** A setting as people know it: its name, icon and what it does. Settings nobody changes often go by their key. */
    @SuppressWarnings("unchecked")
    static String[] about(String key) {
        for (String[] c : COMMON) if (c[0].equalsIgnoreCase(key)) return new String[] {c[1], c[3], c[4]};
        var cv = ConfigCommands.all().get(key);
        String text = cv == null ? null : comment((ModConfigSpec.ValueSpec) Config.SPEC.getSpec().get((List<String>) cv.getPath()));
        return new String[] {key, "minecraft:compass", text == null ? "" : text};
    }

    static String pretty(Object v, String unit) {
        if (v instanceof Boolean b) return b ? "On" : "Off";
        if (v instanceof Double d && (unit.startsWith(" of") || unit.equals("%"))) {
            if (unit.equals("%")) return trim(d) + "%";
            return Math.round(d * 100) + "%" + unit;
        }
        if (v instanceof Double d) return trim(d) + unit;
        if (v instanceof List<?> l) return l.size() + " entries";
        if (unit.equals(" chunks") && v instanceof Integer i) return i == 0 ? "Off" : i + (i == 1 ? " chunk" : " chunks");
        return v + unit;
    }

    static String trim(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }

    private AdminMenu() {}
}

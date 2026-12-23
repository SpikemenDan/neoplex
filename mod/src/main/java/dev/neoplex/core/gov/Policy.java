package dev.neoplex.core.gov;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.rules.ItemTargets;
import dev.neoplex.core.rules.VoteMath;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * /handle: the Economist proposes a change to a rate or price, the server announces it, and Protected players who
 * were Protected when it was made vote for 24 hours. It passes with a yes majority and a quorum. Everything is logged
 * to the court log. Besides plain settings there are five actions: stopBuying, resumeBuying,
 * printMoney, and targetPrice and targetSupply for one item ("minecraft:gunpowder 3", or "auto" to reset).
 */
public final class Policy {
    public static final String STOP = "stopBuying", RESUME = "resumeBuying", PRINT = "printMoney",
            TARGET_PRICE = "targetPrice", TARGET_SUPPLY = "targetSupply";
    public static final List<String> ACTIONS = List.of(STOP, RESUME, PRINT, TARGET_PRICE, TARGET_SUPPLY);
    private static Map<String, ModConfigSpec.ConfigValue<?>> settings;

    /** Every number or on/off setting in neoplexcore-server.toml, by its camelCase name. */
    /** Permanent rules (user 2026-12-23): the daily random bounty can never be voted off, whatever handleLocked says. */
    public static final List<String> PERMANENT = List.of("bountyEnabled", "bountiesPerDay");

    public static Map<String, ModConfigSpec.ConfigValue<?>> settings() {
        if (settings != null) return settings;
        Map<String, ModConfigSpec.ConfigValue<?>> m = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Field f : Config.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers())) continue;
            try {
                Object v = f.get(null);
                if (v instanceof ModConfigSpec.LongValue || v instanceof ModConfigSpec.IntValue
                        || v instanceof ModConfigSpec.DoubleValue || v instanceof ModConfigSpec.BooleanValue)
                    m.put(camel(f.getName()), (ModConfigSpec.ConfigValue<?>) v);
            } catch (IllegalAccessException ignored) {}
        }
        return settings = m;
    }

    static String camel(String constant) {
        StringBuilder b = new StringBuilder();
        boolean up = false;
        for (char ch : constant.toLowerCase(Locale.ROOT).toCharArray()) {
            if (ch == '_') { up = true; continue; }
            b.append(up ? Character.toUpperCase(ch) : ch);
            up = false;
        }
        return b.toString();
    }

    /** Checks a proposal. Returns an error message, or null if it's valid. */
    public static String validate(String setting, String value) {
        if (setting.equalsIgnoreCase(STOP) || setting.equalsIgnoreCase(RESUME)) {
            ResourceLocation id = ResourceLocation.tryParse(value);
            return id != null && BuiltInRegistries.ITEM.containsKey(id) ? null : "Unknown item " + value + ".";
        }
        if (isTarget(setting)) {
            String[] p = value.trim().split("\\s+");
            if (p.length != 2) return "Use: " + setting + " <item> <number or auto>.";
            ResourceLocation id = ResourceLocation.tryParse(p[0]);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return "Unknown item " + p[0] + ".";
            if (!Warehouse.rawGood(id.toString())) return "The government doesn't trade " + id + ", so it has no target.";
            try { ItemTargets.number(p[1]); return null; }
            catch (IllegalArgumentException e) { return "Use a number above 0 (at most 1,000,000,000), or auto."; }
        }
        if (setting.equalsIgnoreCase(PRINT)) return "Printing money was removed: new money only comes from shipping to " + Config.MAINLAND_NAME.get() + ". Only an admin can add money.";
        var v = settings().get(setting);
        if (v == null) return "Unknown setting " + setting + ". Use /handle settings to list them.";
        if (PERMANENT.stream().anyMatch(x -> x.equalsIgnoreCase(setting))) return setting + " is a permanent rule and can't be changed by a vote.";
        if (Config.HANDLE_LOCKED.get().stream().anyMatch(x -> x.trim().equalsIgnoreCase(setting))) return setting + " can't be changed by a vote.";
        try {
            parse(v, value);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    private static boolean isTarget(String setting) {
        return setting.equalsIgnoreCase(TARGET_PRICE) || setting.equalsIgnoreCase(TARGET_SUPPLY);
    }

    private static Object parse(ModConfigSpec.ConfigValue<?> v, String value) {
        try {
            Object o;
            if (v instanceof ModConfigSpec.BooleanValue) {
                if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) throw new IllegalArgumentException("Use true or false.");
                o = Boolean.parseBoolean(value);
            } else if (v instanceof ModConfigSpec.IntValue) o = Integer.parseInt(value);
            else if (v instanceof ModConfigSpec.LongValue) o = Long.parseLong(value);
            else o = Double.parseDouble(value);
            if (!specAccepts(v, o)) throw new IllegalArgumentException(value + " is outside the allowed range for that setting.");
            return o;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(value + " isn't a valid number.");
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean specAccepts(ModConfigSpec.ConfigValue<?> v, Object o) {
        try {
            var spec = Config.SPEC.getSpec().get(v.getPath());
            return !(spec instanceof ModConfigSpec.ValueSpec vs) || vs.test(o);
        } catch (Exception e) {
            return true;
        }
    }

    public static String current(String setting, String value) {
        if (isTarget(setting)) {
            String id = ResourceLocation.parse(value.trim().split("\\s+")[0]).toString();
            return ItemTargets.text(setting.equalsIgnoreCase(TARGET_PRICE) ? Warehouse.targetPrice(id) : Math.rint(Warehouse.target(id)));
        }
        if (setting.equalsIgnoreCase(STOP) || setting.equalsIgnoreCase(RESUME) || setting.equalsIgnoreCase(PRINT)) return "-";
        var v = settings().get(setting);
        return v == null ? "?" : String.valueOf(v.get());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void apply(MinecraftServer server, String setting, String value, String who) {
        if (setting.equalsIgnoreCase(STOP) || setting.equalsIgnoreCase(RESUME)) {
            setBuying(server, value, setting.equalsIgnoreCase(STOP), who);
            return;
        }
        if (setting.equalsIgnoreCase(PRINT)) {
            Treasury.print(server, Long.parseLong(value), "vote: " + who);
            Government.announce(server, Economies.fmt(Long.parseLong(value)) + " of new money was printed into the treasury.");
            return;
        }
        if (isTarget(setting)) {
            String[] p = value.trim().split("\\s+");
            Config.ITEM_TARGETS.set(ItemTargets.with(Config.ITEM_TARGETS.get(), ResourceLocation.parse(p[0]).toString(),
                    setting.equalsIgnoreCase(TARGET_PRICE), ItemTargets.number(p[1])));
            Config.ITEM_TARGETS.save();
            Warehouse.log(server, "[handle] " + setting + " " + value + " (" + who + ")");
            return;
        }
        ModConfigSpec.ConfigValue v = settings().get(setting);
        v.set(parse(v, value));
        v.save();
        Warehouse.log(server, "[handle] " + setting + " = " + value + " (" + who + ")");
    }

    public static void setBuying(MinecraftServer server, String id, boolean stop, String who) {
        List<String> list = new ArrayList<>(Config.NOT_BOUGHT.get());
        list.remove(id);
        if (stop) list.add(id);
        Config.NOT_BOUGHT.set(list);
        Config.NOT_BOUGHT.save();
        Warehouse.log(server, "[market] " + who + (stop ? " stopped buying " : " resumed buying ") + id);
    }

    // ---- Proposals ----

    /** Everyone votes, Settlers and Drifters alike, if they played at least activeMinHours in the last 7 days (keeps idle alts out). */
    public static boolean canVote(PlayerRecord r) {
        return r.activeLastDays(dev.neoplex.core.market.PriceHistory.dayNow(), 7) >= Config.ACTIVE_MIN_HOURS.get() * 60;
    }

    public static int activeProtected(MinecraftServer server) {
        int n = 0;
        for (PlayerRecord r : PPData.get(server).players.values()) if (canVote(r)) n++;
        return n;
    }

    public static CompoundTag propose(MinecraftServer server, UUID by, String byName, String setting, String value) {
        PPData d = PPData.get(server);
        CompoundTag t = new CompoundTag();
        int id = ++d.nextProposalId;
        long now = System.currentTimeMillis();
        t.putInt("id", id);
        t.putString("setting", setting);
        t.putString("value", value);
        t.putString("old", current(setting, value));
        t.putString("by", byName);
        t.putLong("created", now);
        t.putLong("ends", now + Config.VOTE_HOURS.get() * 3_600_000L);
        t.putString("state", "open");
        ListTag eligible = new ListTag();
        d.players.forEach((u, r) -> { if (canVote(r)) eligible.add(StringTag.valueOf(u.toString())); });
        t.put("eligible", eligible);
        t.put("yes", new ListTag());
        t.put("no", new ListTag());
        t.putInt("quorum", VoteMath.quorum(activeProtected(server), Config.QUORUM_SHARE.get(), Config.QUORUM_MIN.get()));
        d.proposals.add(t);
        d.setDirty();
        Government.announce(server, "Proposal #" + id + " by " + byName + ": " + describe(t)
                + ". Settlers vote with /handle vote " + id + " yes|no within " + Config.VOTE_HOURS.get() + " hours.");
        Warehouse.log(server, "[handle] proposal #" + id + " by " + byName + ": " + describe(t));
        return t;
    }

    public static String describe(CompoundTag t) {
        String s = t.getString("setting"), v = t.getString("value");
        if (s.equalsIgnoreCase(STOP)) return "stop buying " + v;
        if (s.equalsIgnoreCase(RESUME)) return "buy " + v + " again";
        if (s.equalsIgnoreCase(PRINT)) return "print " + v + " " + Config.CURRENCY_NAME.get() + " into the treasury";
        if (isTarget(s)) {
            String[] p = v.trim().split("\\s+");
            return "set the target " + (s.equalsIgnoreCase(TARGET_PRICE) ? "price" : "supply") + " of " + p[0] + " from " + t.getString("old") + " to " + p[1];
        }
        return "set " + s + " from " + t.getString("old") + " to " + v;
    }

    public static CompoundTag find(MinecraftServer server, int id) {
        for (CompoundTag t : PPData.get(server).proposals) if (t.getInt("id") == id) return t;
        return null;
    }

    private static boolean contains(ListTag l, UUID id) {
        for (Tag x : l) if (x.getAsString().equals(id.toString())) return true;
        return false;
    }

    private static void removeFrom(ListTag l, UUID id) {
        l.removeIf(x -> x.getAsString().equals(id.toString()));
    }

    /** Returns a message for the voter. */
    public static String vote(MinecraftServer server, UUID voter, int id, boolean yes) {
        CompoundTag t = find(server, id);
        if (t == null) return "No proposal #" + id + ".";
        if (!t.getString("state").equals("open")) return "Proposal #" + id + " is closed (" + t.getString("state") + ").";
        if (!contains(t.getList("eligible", Tag.TAG_STRING), voter)) return "Only players with " + Config.ACTIVE_MIN_HOURS.get() + " hours played in the 7 days before #" + id + " was proposed can vote on it.";
        ListTag ys = t.getList("yes", Tag.TAG_STRING), ns = t.getList("no", Tag.TAG_STRING);
        removeFrom(ys, voter);
        removeFrom(ns, voter);
        (yes ? ys : ns).add(StringTag.valueOf(voter.toString()));
        t.put("yes", ys);
        t.put("no", ns);
        PPData.get(server).setDirty();
        return "Voted " + (yes ? "yes" : "no") + " on #" + id + ". Now " + ys.size() + " yes, " + ns.size() + " no (" + t.getInt("quorum") + " votes needed).";
    }

    /** Once a minute: closes proposals whose voting time is over. */
    public static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        for (CompoundTag t : new ArrayList<>(PPData.get(server).proposals))
            if (t.getString("state").equals("open") && now >= t.getLong("ends")) close(server, t);
    }

    public static void close(MinecraftServer server, CompoundTag t) {
        ListTag ys = t.getList("yes", Tag.TAG_STRING), ns = t.getList("no", Tag.TAG_STRING);
        int pres = -1;
        for (UUID p : Government.holders(server, Role.PRESIDENT)) pres = contains(ys, p) ? 1 : contains(ns, p) ? 0 : pres;
        int r = VoteMath.result(ys.size(), ns.size(), t.getInt("quorum"), pres, Config.VOTE_MAJORITY.get());
        String state = r == 1 ? "passed" : r == 0 ? "failed" : "no quorum";
        t.putString("state", state);
        PPData.get(server).setDirty();
        String line = "Proposal #" + t.getInt("id") + " (" + describe(t) + ") " + state + ": " + ys.size() + " yes, " + ns.size() + " no.";
        Government.announce(server, line);
        Warehouse.log(server, "[handle] " + line);
        if (r == 1) apply(server, t.getString("setting"), t.getString("value"), "proposal #" + t.getInt("id"));
    }

    /** Admin or President override: passes or rejects a proposal now. Logged for the court. */
    public static String force(MinecraftServer server, int id, boolean pass, String who) {
        CompoundTag t = find(server, id);
        if (t == null) return "No proposal #" + id + ".";
        if (!t.getString("state").equals("open")) return "Proposal #" + id + " is already closed.";
        if (pass && t.getString("setting").equalsIgnoreCase(PRINT)) return "Printing money needs a vote. It can't be forced through.";
        t.putString("state", pass ? "forced through" : "vetoed");
        PPData.get(server).setDirty();
        String line = "Proposal #" + id + " (" + describe(t) + ") was " + (pass ? "forced through" : "vetoed") + " by " + who + ".";
        Government.announce(server, line);
        Warehouse.log(server, "[handle] OVERRIDE " + line);
        if (pass) apply(server, t.getString("setting"), t.getString("value"), who + " override");
        return line;
    }

    /** A Supreme Court justice reverses an override: a forced-through change is put back, a veto reopens the vote. */
    public static String reverse(MinecraftServer server, int id, String who) {
        CompoundTag t = find(server, id);
        if (t == null) return "No proposal #" + id + ".";
        String state = t.getString("state"), setting = t.getString("setting"), value = t.getString("value");
        if (state.equals("vetoed")) {
            t.putString("state", "open");
            t.putLong("ends", System.currentTimeMillis() + Config.VOTE_HOURS.get() * 3_600_000L);
        } else if (state.equals("forced through")) {
            String old = t.getString("old");
            if (setting.equalsIgnoreCase(STOP)) apply(server, RESUME, value, who + " reversal");
            else if (setting.equalsIgnoreCase(RESUME)) apply(server, STOP, value, who + " reversal");
            else if (isTarget(setting)) apply(server, setting, value.trim().split("\\s+")[0] + " " + old, who + " reversal");
            else if (!old.isEmpty() && !old.equals("?") && !old.equals("-")) apply(server, setting, old, who + " reversal");
            t.putString("state", "reversed");
        } else return "Only an override (forced through or vetoed) can be reversed.";
        PPData.get(server).setDirty();
        String line = "Proposal #" + id + " (" + describe(t) + "): the override was reversed by " + who + ".";
        Government.announce(server, line);
        Warehouse.log(server, "[court] " + line);
        return line;
    }

    public static List<String> list(MinecraftServer server, boolean openOnly) {
        List<String> out = new ArrayList<>();
        List<CompoundTag> all = PPData.get(server).proposals;
        for (int i = all.size() - 1; i >= 0 && out.size() < 10; i--) {
            CompoundTag t = all.get(i);
            boolean open = t.getString("state").equals("open");
            if (openOnly && !open) continue;
            String time = open ? ", " + Math.max(0, (t.getLong("ends") - System.currentTimeMillis()) / 60_000) + " min left" : "";
            out.add("#" + t.getInt("id") + " " + describe(t) + " [" + t.getString("state") + time + "] "
                    + t.getList("yes", Tag.TAG_STRING).size() + " yes / " + t.getList("no", Tag.TAG_STRING).size() + " no, needs " + t.getInt("quorum"));
        }
        return out;
    }

    private Policy() {}
}

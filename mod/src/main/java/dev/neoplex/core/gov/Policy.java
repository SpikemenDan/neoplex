package dev.neoplex.core.gov;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.rules.ItemTargets;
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
 * /handle: rates and prices change only with an economy warrant, a court document a justice issues to one player for
 * one setting and value, used once (voting happens outside the game). Everything is logged to the court log. Besides
 * plain settings there are four actions: stopBuying, resumeBuying, and targetPrice and targetSupply for one item
 * ("minecraft:gunpowder 3", or "auto" to reset).
 */
public final class Policy {
    public static final String STOP = "stopBuying", RESUME = "resumeBuying", PRINT = "printMoney", // printMoney: always refused
            TARGET_PRICE = "targetPrice", TARGET_SUPPLY = "targetSupply";
    public static final List<String> ACTIONS = List.of(STOP, RESUME, TARGET_PRICE, TARGET_SUPPLY);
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
            if (!Warehouse.traded(id.toString())) return "The government doesn't trade " + id + ", so it has no target.";
            try { ItemTargets.number(p[1]); return null; }
            catch (IllegalArgumentException e) { return "Use a number above 0 (at most 1,000,000,000), or auto."; }
        }
        if (setting.equalsIgnoreCase(PRINT)) return "Printing money was removed: new money only comes from shipping to " + Config.MAINLAND_NAME.get() + ". Only an admin can add money.";
        var v = settings().get(setting);
        if (v == null) return "Unknown setting " + setting + ". Use /handle settings to list them.";
        if (PERMANENT.stream().anyMatch(x -> x.equalsIgnoreCase(setting))) return setting + " is a permanent rule and can't be changed.";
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
            String pool = Warehouse.pool(ResourceLocation.parse(p[0]).toString());
            Config.ITEM_TARGETS.set(ItemTargets.with(Config.ITEM_TARGETS.get(), pool,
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
        String pool = Warehouse.pool(id);
        List<String> list = new ArrayList<>(Config.NOT_BOUGHT.get());
        list.remove(id);
        list.removeAll(Warehouse.groupMembers(pool));
        if (stop) list.add(pool);
        Config.NOT_BOUGHT.set(list);
        Config.NOT_BOUGHT.save();
        Warehouse.log(server, "[market] " + who + (stop ? " stopped buying " : " resumed buying ") + pool);
    }

    // ---- Proposals ----

    // ---- Economy warrants (user 2026-12-23): voting happens outside the game; a justice's document lets the
    // Treasurer change one setting once. Everything is logged for the court. ----

    private static ListTag warrants(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (!d.extra.contains("econWarrants")) d.extra.put("econWarrants", new ListTag());
        return d.extra.getList("econWarrants", Tag.TAG_COMPOUND);
    }

    /** A justice issues an economy warrant to one player for one setting and value. Returns a message. */
    public static String issue(MinecraftServer server, String justice, UUID to, String toName, String setting, String value, String reason) {
        String err = validate(setting, value);
        if (err != null) return err;
        PPData d = PPData.get(server);
        int id = ++d.nextProposalId;
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putUUID("to", to);
        t.putString("toName", toName);
        t.putString("setting", setting);
        t.putString("value", value);
        t.putString("by", justice);
        t.putString("reason", reason);
        t.putLong("at", System.currentTimeMillis());
        warrants(server).add(t);
        d.setDirty();
        Warehouse.log(server, "[court] Justice " + justice + " issued economy warrant #" + id + " to " + toName + ": set " + setting + " to " + value + " (" + reason + ")");
        Government.announce(server, "Justice " + justice + " issued economy warrant #" + id + ": " + toName + " may set " + setting + " to " + value + ".");
        return "Issued economy warrant #" + id + " to " + toName + ".";
    }

    /** The holder uses their warrant: the change applies once and the warrant is spent. */
    public static String use(MinecraftServer server, UUID who, String whoName, int id) {
        ListTag list = warrants(server);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            if (t.getInt("id") != id) continue;
            if (!t.getUUID("to").equals(who)) return "Economy warrant #" + id + " isn't yours.";
            if (t.getBoolean("used")) return "Economy warrant #" + id + " was already used.";
            String setting = t.getString("setting"), value = t.getString("value");
            String err = validate(setting, value); // the setting may have been locked since
            if (err != null) return err;
            String old = current(setting, value);
            apply(server, setting, value, whoName + " (economy warrant #" + id + ")");
            t.putBoolean("used", true);
            t.putLong("usedAt", System.currentTimeMillis());
            PPData.get(server).setDirty();
            Warehouse.log(server, "[court] " + whoName + " used economy warrant #" + id + ": " + setting + " " + old + " -> " + value);
            Government.announce(server, whoName + " used economy warrant #" + id + ": " + setting + " is now " + value + " (was " + old + ").");
            return "Done: " + setting + " is now " + value + ".";
        }
        return "No economy warrant #" + id + ".";
    }

    public static String revoke(MinecraftServer server, String justice, int id) {
        ListTag list = warrants(server);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            if (t.getInt("id") != id || t.getBoolean("used")) continue;
            list.remove(i);
            PPData.get(server).setDirty();
            Warehouse.log(server, "[court] Justice " + justice + " revoked economy warrant #" + id);
            return "Revoked economy warrant #" + id + ".";
        }
        return "No unused economy warrant #" + id + ".";
    }

    /** An economy warrant nobody has used yet. */
    public record Open(int id, UUID to, String toName, String setting, String value, String by) {}

    public static List<Open> open(MinecraftServer server) {
        List<Open> out = new ArrayList<>();
        for (Tag x : warrants(server)) {
            CompoundTag t = (CompoundTag) x;
            if (!t.getBoolean("used")) out.add(new Open(t.getInt("id"), t.getUUID("to"), t.getString("toName"), t.getString("setting"), t.getString("value"), t.getString("by")));
        }
        return out;
    }

    /** Unused warrants, or all of them. */
    public static List<String> list(MinecraftServer server, boolean openOnly) {
        List<String> out = new ArrayList<>();
        ListTag list = warrants(server);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            if (openOnly && t.getBoolean("used")) continue;
            out.add("#" + t.getInt("id") + " " + t.getString("toName") + ": set " + t.getString("setting") + " to " + t.getString("value")
                    + " (Justice " + t.getString("by") + ", " + t.getString("reason") + ")" + (t.getBoolean("used") ? ", used" : ""));
        }
        return out;
    }

    private Policy() {}
}

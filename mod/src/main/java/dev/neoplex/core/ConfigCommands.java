package dev.neoplex.core;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * /ppadmin config list [filter] | get <name> | set <name> <value>: view and change any Neoplex Core setting in game,
 * text and lists included. Lists are written with ";" between entries. Changes are saved to neoplexcore-server.toml.
 */
public final class ConfigCommands {
    /** Every setting by its name (last part of the path), e.g. protectionDailyFee. */
    public static Map<String, ModConfigSpec.ConfigValue<?>> all() {
        Map<String, ModConfigSpec.ConfigValue<?>> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        walk(Config.SPEC.getValues(), out);
        return out;
    }

    private static void walk(UnmodifiableConfig cfg, Map<String, ModConfigSpec.ConfigValue<?>> out) {
        for (var e : cfg.valueMap().entrySet()) {
            Object v = e.getValue();
            if (v instanceof ModConfigSpec.ConfigValue<?> cv) out.put(e.getKey(), cv);
            else if (v instanceof UnmodifiableConfig sub) walk(sub, out);
        }
    }

    public static String show(Object v) {
        if (v instanceof List<?> l) return l.isEmpty() ? "(empty)" : String.join("; ", l.stream().map(String::valueOf).toList());
        return String.valueOf(v);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static String set(String name, String raw) {
        ModConfigSpec.ConfigValue cv = all().get(name);
        if (cv == null) return "No setting called " + name + ". Try /ppadmin config list.";
        Object cur = cv.get(), val;
        raw = raw.trim();
        try {
            if (cur instanceof Boolean) {
                if (!raw.equalsIgnoreCase("true") && !raw.equalsIgnoreCase("false")) return name + " is true or false.";
                val = Boolean.parseBoolean(raw);
            } else if (cur instanceof Integer) val = Integer.parseInt(raw);
            else if (cur instanceof Long) val = Long.parseLong(raw);
            else if (cur instanceof Double) val = Double.parseDouble(raw);
            else if (cur instanceof List<?>) val = raw.isEmpty() || raw.equalsIgnoreCase("(empty)") ? new ArrayList<String>()
                    : new ArrayList<>(Arrays.stream(raw.split(";")).map(String::trim).filter(x -> !x.isEmpty()).toList());
            else val = raw;
        } catch (NumberFormatException e) {
            return name + " needs a number.";
        }
        ModConfigSpec.ValueSpec spec = (ModConfigSpec.ValueSpec) Config.SPEC.getSpec().get((List<String>) cv.getPath());
        if (spec != null && !spec.test(val)) return "That value isn't allowed for " + name + (spec.getRange() != null ? " (range " + spec.getRange() + ")" : "") + ".";
        Object old = cv.get();
        cv.set(val);
        cv.save();
        return name + " changed from " + show(old) + " to " + show(cv.get()) + ".";
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(literal("ppadmin").requires(s -> s.hasPermission(2)).then(literal("config")
                .then(literal("list").executes(c -> list(c.getSource(), ""))
                        .then(argument("filter", StringArgumentType.word()).executes(c -> list(c.getSource(), StringArgumentType.getString(c, "filter")))))
                .then(literal("get").then(argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(all().keySet(), b))
                        .executes(c -> {
                            String n = StringArgumentType.getString(c, "name");
                            var cv = all().get(n);
                            if (cv == null) return say(c.getSource(), "No setting called " + n + ".");
                            ModConfigSpec.ValueSpec spec = (ModConfigSpec.ValueSpec) Config.SPEC.getSpec().get((List<String>) cv.getPath());
                            String comment = spec == null || spec.getComment() == null ? "" : "\n " + spec.getComment().replace('\n', ' ');
                            String range = spec != null && spec.getRange() != null ? "\n Range: " + spec.getRange() : "";
                            return say(c.getSource(), n + " = " + show(cv.get()) + comment + range);
                        })))
                .then(literal("set").then(argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(all().keySet(), b))
                        .then(argument("value", StringArgumentType.greedyString()).executes(c -> {
                            String r = set(StringArgumentType.getString(c, "name"), StringArgumentType.getString(c, "value"));
                            dev.neoplex.core.market.Warehouse.log(c.getSource().getServer(), "[admin] " + c.getSource().getTextName() + ": " + r);
                            return say(c.getSource(), r);
                        }))))));
    }

    private static int list(CommandSourceStack s, String filter) {
        StringBuilder b = new StringBuilder("Settings" + (filter.isEmpty() ? "" : " matching \"" + filter + "\"") + ":");
        int n = 0;
        for (var e : all().entrySet()) {
            if (!filter.isEmpty() && !e.getKey().toLowerCase().contains(filter.toLowerCase())) continue;
            String v = show(e.getValue().get());
            b.append("\n ").append(e.getKey()).append(" = ").append(v.length() > 80 ? v.substring(0, 77) + "..." : v);
            n++;
        }
        if (n == 0) b.append(" none.");
        return say(s, b.toString());
    }

    private static int say(CommandSourceStack s, String msg) {
        s.sendSystemMessage(Theme.msg(msg));
        return 1;
    }

    private ConfigCommands() {}
}

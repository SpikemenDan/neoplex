package dev.neoplex.core.gov;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Government roles. Six are built in; admins can add custom roles with /ppadmin role create. Elections happen outside
 * the game and an admin assigns the winners. What a role may do is its set of {@link Perm}s. Built-in roles keep their
 * fixed powers (the President's emergency override and money printing are never grantable); seats, pay and terms of
 * built-in roles come from the config, a custom role carries its own.
 */
public final class Role {
    /** Powers a role can have. Override and money printing are deliberately not here. */
    public enum Perm {
        HIRE("hire", "hire and pay employees"),
        TREASURY("treasury", "see the treasury"),
        PAY("pay", "(no longer used: nobody can take money out of the treasury)"),
        WAREHOUSE("warehouse", "run the warehouse and market counters"),
        SERVICES("services", "mark trains, roads, docks and other service areas"),
        BANK("bank", "certify bank books"),
        LAND_WARRANTS("landwarrants", "give Drifters land warrants"),
        COURT("court", "charge and fine players, issue and revoke Sheriff warrants, reverse overrides"),
        ENFORCE("enforce", "start bounties, get robbery alarms and use Sheriff warrants"),
        PROPOSE("propose", "propose /handle changes");

        public final String id, what;

        Perm(String id, String what) { this.id = id; this.what = what; }

        public static Perm parse(String s) {
            for (Perm p : values()) if (p.id.equalsIgnoreCase(s.trim()) || p.name().equalsIgnoreCase(s.trim())) return p;
            return null;
        }
    }

    public static final Role PRESIDENT = builtIn("PRESIDENT", "President", 1, "Leads the government, breaks tie votes, holds the emergency override",
            Perm.TREASURY, Perm.LAND_WARRANTS, Perm.SERVICES, Perm.WAREHOUSE, Perm.BANK);
    public static final Role ECONOMIST = builtIn("ECONOMIST", "Economist", 1, "Changes rates and prices with /handle, using an economy warrant from a justice", Perm.TREASURY, Perm.PROPOSE);
    public static final Role TREASURER = builtIn("TREASURER", "Treasurer", 1, "Runs the treasury and the government bank", Perm.TREASURY, Perm.BANK);
    public static final Role MINISTER = builtIn("MINISTER", "Infrastructure Minister", 1, "Runs the warehouse, counters, trains and roads; hires employees",
            Perm.LAND_WARRANTS, Perm.SERVICES, Perm.WAREHOUSE, Perm.BANK);
    public static final Role SHERIFF = builtIn("SHERIFF", "Sheriff", 1, "Starts bounties and carries out court warrants", Perm.ENFORCE);
    public static final Role JUSTICE = builtIn("JUSTICE", "Supreme Court justice", 3, "Hears cases, sets fines, issues warrants and can reverse an override", Perm.COURT);

    private static final Map<String, Role> BUILT_IN = new LinkedHashMap<>();
    private static final Map<String, Role> CUSTOM = new LinkedHashMap<>();

    static {
        for (Role r : List.of(PRESIDENT, ECONOMIST, TREASURER, MINISTER, SHERIFF, JUSTICE)) BUILT_IN.put(r.key, r);
    }

    private final String key;
    public String pretty;
    public final int seats; // built-in default, the config can change it
    public String duties;
    public final boolean custom;
    public final Set<Perm> perms;
    // custom roles only
    public int customSeats = 1, customTermDays = 14;
    public long customWage = 0;

    private Role(String key, String pretty, int seats, String duties, boolean custom, Set<Perm> perms) {
        this.key = key;
        this.pretty = pretty;
        this.seats = seats;
        this.duties = duties;
        this.custom = custom;
        this.perms = perms;
    }

    private static Role builtIn(String key, String pretty, int seats, String duties, Perm... perms) {
        Set<Perm> s = EnumSet.noneOf(Perm.class);
        Collections.addAll(s, perms);
        return new Role(key, pretty, seats, duties, false, Collections.unmodifiableSet(s));
    }

    public String name() { return key; }

    public boolean can(Perm p) { return perms.contains(p); }

    @Override public String toString() { return key; }

    public static List<Role> values() {
        List<Role> all = new ArrayList<>(BUILT_IN.values());
        all.addAll(CUSTOM.values());
        return all;
    }

    public static Role parse(String s) {
        if (s == null) return null;
        String k = s.trim().toUpperCase(Locale.ROOT);
        Role r = BUILT_IN.get(k);
        return r != null ? r : CUSTOM.get(k);
    }

    public static String keyFor(String s) {
        return s.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_");
    }

    // ---- custom roles ----

    public static String create(String id, String pretty, int seats, int termDays, long wage, Set<Perm> perms) {
        String k = keyFor(id);
        if (k.isEmpty()) return "Give the role an id, like deputy.";
        if (BUILT_IN.containsKey(k) || CUSTOM.containsKey(k)) return "A role called " + k.toLowerCase(Locale.ROOT) + " already exists.";
        Role r = new Role(k, pretty, seats, "Custom role", true, EnumSet.noneOf(Perm.class));
        r.perms.addAll(perms);
        r.customSeats = Math.max(1, seats);
        r.customTermDays = Math.max(1, termDays);
        r.customWage = Math.max(0, wage);
        CUSTOM.put(k, r);
        return null;
    }

    public static boolean delete(String id) {
        return CUSTOM.remove(keyFor(id)) != null;
    }

    public static void clearCustom() { CUSTOM.clear(); }

    public static CompoundTag saveCustom() {
        CompoundTag all = new CompoundTag();
        for (Role r : CUSTOM.values()) {
            CompoundTag t = new CompoundTag();
            t.putString("pretty", r.pretty);
            t.putString("duties", r.duties);
            t.putInt("seats", r.customSeats);
            t.putInt("term", r.customTermDays);
            t.putLong("wage", r.customWage);
            ListTag p = new ListTag();
            for (Perm x : r.perms) p.add(StringTag.valueOf(x.name()));
            t.put("perms", p);
            all.put(r.key, t);
        }
        return all;
    }

    public static void loadCustom(CompoundTag all) {
        CUSTOM.clear();
        for (String k : all.getAllKeys()) {
            CompoundTag t = all.getCompound(k);
            Set<Perm> perms = EnumSet.noneOf(Perm.class);
            for (Tag x : t.getList("perms", Tag.TAG_STRING)) { Perm p = Perm.parse(x.getAsString()); if (p != null) perms.add(p); }
            create(k, t.getString("pretty"), t.getInt("seats"), t.getInt("term"), t.getLong("wage"), perms);
            Role r = CUSTOM.get(keyFor(k));
            if (r != null && t.contains("duties")) r.duties = t.getString("duties");
        }
    }

    public String permList() {
        if (perms.isEmpty()) return "none";
        return String.join(", ", perms.stream().map(p -> p.id).toList());
    }
}

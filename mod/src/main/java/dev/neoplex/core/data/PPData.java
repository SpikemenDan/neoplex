package dev.neoplex.core.data;

import dev.neoplex.core.Config;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * All persistent state, saved with the overworld as data/neoplexcore.dat.
 * One file keeps backups simple: Simple Backups already copies the world folder.
 */
public final class PPData extends SavedData {
    private static final String NAME = "neoplexcore";

    public final Map<UUID, PlayerRecord> players = new HashMap<>();
    /** Price paid per claimed chunk, keyed "dimension|x|z", so unclaiming can refund a share. */
    public final Map<String, Long> landPaid = new HashMap<>();
    /** Warrants: player -> dimension -> chunks they may still claim there. */
    public final Map<UUID, Map<String, Integer>> warrants = new HashMap<>();

    /** Treasury: government money, all money ever issued (start + printed), and the daily ledger per category. */
    public long treasury, issued;
    public boolean treasuryStarted;
    public final Map<String, dev.neoplex.core.rules.Series> flows = new HashMap<>();

    /** Warehouse: registered vault blocks ("dimension|x|y|z") and certified market counters by name. */
    public final java.util.List<String> vaults = new java.util.ArrayList<>();
    public final Map<String, Counter> counters = new java.util.TreeMap<>();
    /** Stock the warehouse should hold according to its own sales and purchases (for the theft audit). */
    public final Map<String, Long> expectedStock = new HashMap<>();
    public final Map<String, Integer> auditStrikes = new HashMap<>();

    /** Government: elected roles (role name -> holders), employees (player -> the role that hired them), policy votes. */
    public final Map<String, List<UUID>> roles = new java.util.TreeMap<>();
    public final Map<UUID, String> employees = new HashMap<>();
    public final List<CompoundTag> proposals = new ArrayList<>();
    public int nextProposalId = 0;
    /** Wages and hire costs are multiplied by this; follows the price index, at most a few % a day. */
    public double payFactor = 1.0;
    public long lastIndexDay = -1;
    /** Farm tax owed since the last daily bill (claim owner -> spurs), and government service areas. */
    public final Map<UUID, Double> taxDue = new HashMap<>();
    public long lastTaxDay = -1;
    /** Last day Plunderer land fees were billed. */
    public long lastLandFeeDay = -1;
    public final Map<String, CompoundTag> services = new java.util.TreeMap<>();

    /** A certified market counter: the block players click, where sold items go, and where bought items come from. */
    /** ATMs by position key: owner (null = government) and fee. Robbers with a price on their head. */
    public final Map<String, Atm> atms = new java.util.TreeMap<>();
    public final Map<UUID, Long> wanted = new HashMap<>();
    /** Small newer state (terms, payment limits, road passes), saved as-is. */
    public CompoundTag extra = new CompoundTag();

    public PPData() { dev.neoplex.core.gov.Role.clearCustom(); }

    public static final class Atm {
        public UUID owner;
        public double fee;
        public Atm(UUID owner, double fee) { this.owner = owner; this.fee = fee; }
    }

    public static final class Counter {
        /** pos = the lectern the counter's book was last used on ("" until placed); token = the certified book's id. */
        public String pos, intake, shelf, token = "", kind = "market"; // kind: market or bank
        /** What players sold here lately that isn't on sale yet. */
        public final dev.neoplex.core.rules.Hold hold = new dev.neoplex.core.rules.Hold();
        public Counter(String pos, String intake, String shelf) { this.pos = pos; this.intake = intake; this.shelf = shelf; }
    }

    /** Price history per item id (plus "neoplex:economy" and "neoplex:volume"): hourly for 7 days, daily forever. */
    public final Map<String, dev.neoplex.core.rules.Series> hourly = new HashMap<>();
    public final Map<String, dev.neoplex.core.rules.Series> daily = new HashMap<>();
    public long lastHistoryHour = -1;

    /** Epoch day interest was last charged on. */
    public long lastInterestDay = -1;

    // Daily bounty
    public UUID bountyTarget;
    public int bountyTicksLeft;
    public long bountyLastStartDay = -1;
    public final List<UUID> bountyPastTargets = new ArrayList<>();

    public static PPData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PPData::new, PPData::load, null), NAME);
    }

    public PlayerRecord player(UUID id) {
        return players.computeIfAbsent(id, k -> {
            setDirty();
            PlayerRecord r = new PlayerRecord(Status.parse(Config.DEFAULT_STATUS.get(), Status.PLUNDERER));
            if (r.status == Status.PROTECTED) r.freeDays = Config.NEW_SETTLER_FREE_DAYS.get(); // no joining fee, a few free days
            return r;
        });
    }

    public static String chunkKey(String dim, int x, int z) {
        return dim + "|" + x + "|" + z;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag p = new CompoundTag();
        players.forEach((id, r) -> p.put(id.toString(), r.save()));
        tag.put("players", p);

        CompoundTag land = new CompoundTag();
        landPaid.forEach(land::putLong);
        tag.put("landPaid", land);

        CompoundTag w = new CompoundTag();
        warrants.forEach((id, dims) -> {
            CompoundTag d = new CompoundTag();
            dims.forEach(d::putInt);
            w.put(id.toString(), d);
        });
        tag.put("warrants", w);

        CompoundTag b = new CompoundTag();
        if (bountyTarget != null) b.putUUID("target", bountyTarget);
        b.putInt("ticksLeft", bountyTicksLeft);
        b.putLong("lastDay", bountyLastStartDay);
        ListTag past = new ListTag();
        bountyPastTargets.forEach(u -> past.add(StringTag.valueOf(u.toString())));
        b.put("past", past);
        tag.put("bounty", b);
        tag.putLong("lastInterestDay", lastInterestDay);
        tag.putLong("treasury", treasury);
        tag.putLong("issued", issued);
        tag.putBoolean("treasuryStarted", treasuryStarted);
        tag.put("flows", saveSeries(flows));
        ListTag vl = new ListTag();
        vaults.forEach(v -> vl.add(StringTag.valueOf(v)));
        tag.put("vaults", vl);
        CompoundTag ct = new CompoundTag();
        counters.forEach((name, c) -> {
            CompoundTag one = new CompoundTag();
            one.putString("pos", c.pos == null ? "" : c.pos);
            one.putString("token", c.token == null ? "" : c.token);
            one.putString("kind", c.kind);
            // First key in "intake"/"shelf" (what older versions read), extra ones apart, so a rollback stays safe.
            putKeys(one, "intake", c.intake);
            putKeys(one, "shelf", c.shelf);
            if (!c.hold.isEmpty()) { // older versions skip this
                CompoundTag held = new CompoundTag();
                c.hold.goods.forEach((id, g) -> {
                    CompoundTag i = new CompoundTag();
                    i.putInt("seen", g.seen);
                    i.putIntArray("n", g.lots.stream().mapToInt(dev.neoplex.core.rules.Hold.Lot::n).toArray());
                    i.putLongArray("until", g.lots.stream().mapToLong(dev.neoplex.core.rules.Hold.Lot::until).toArray());
                    held.put(id, i);
                });
                one.put("held", held);
            }
            ct.put(name, one);
        });
        tag.put("counters", ct);
        CompoundTag at = new CompoundTag();
        atms.forEach((k, a) -> {
            CompoundTag one = new CompoundTag();
            if (a.owner != null) one.putUUID("owner", a.owner);
            one.putDouble("fee", a.fee);
            at.put(k, one);
        });
        tag.put("atms", at);
        CompoundTag wt = new CompoundTag();
        wanted.forEach((u, v) -> wt.putLong(u.toString(), v));
        tag.put("wanted", wt);
        extra.put("customRoles", dev.neoplex.core.gov.Role.saveCustom());
        tag.put("extra", extra);
        CompoundTag ex = new CompoundTag();
        expectedStock.forEach(ex::putLong);
        tag.put("expectedStock", ex);
        CompoundTag rl = new CompoundTag();
        roles.forEach((role, ids) -> {
            ListTag l = new ListTag();
            ids.forEach(u -> l.add(StringTag.valueOf(u.toString())));
            rl.put(role, l);
        });
        tag.put("roles", rl);
        CompoundTag emp = new CompoundTag();
        employees.forEach((u, role) -> emp.putString(u.toString(), role));
        tag.put("employees", emp);
        ListTag props = new ListTag();
        props.addAll(proposals);
        tag.put("proposals", props);
        tag.putInt("nextProposalId", nextProposalId);
        tag.putDouble("payFactor", payFactor);
        tag.putLong("lastIndexDay", lastIndexDay);
        CompoundTag tax = new CompoundTag();
        taxDue.forEach((u, v) -> tax.putDouble(u.toString(), v));
        tag.put("taxDue", tax);
        tag.putLong("lastTaxDay", lastTaxDay);
        tag.putLong("lastLandFeeDay", lastLandFeeDay);
        CompoundTag sv = new CompoundTag();
        services.forEach(sv::put);
        tag.put("services", sv);
        tag.put("hourly", saveSeries(hourly));
        tag.put("daily", saveSeries(daily));
        tag.putLong("lastHistoryHour", lastHistoryHour);
        return tag;
    }


    private static CompoundTag saveSeries(Map<String, dev.neoplex.core.rules.Series> m) {
        CompoundTag t = new CompoundTag();
        m.forEach((k, ser) -> {
            CompoundTag one = new CompoundTag();
            long[] keys = new long[ser.size()];
            ListTag vals = new ListTag();
            for (int i = 0; i < ser.size(); i++) { keys[i] = ser.bucket(i); vals.add(net.minecraft.nbt.DoubleTag.valueOf(ser.value(i))); }
            one.putLongArray("k", keys);
            one.put("v", vals);
            t.put(k, one);
        });
        return t;
    }

    private static void loadSeries(CompoundTag t, Map<String, dev.neoplex.core.rules.Series> into) {
        for (String k : t.getAllKeys()) {
            CompoundTag one = t.getCompound(k);
            long[] keys = one.getLongArray("k");
            ListTag vals = one.getList("v", Tag.TAG_DOUBLE);
            dev.neoplex.core.rules.Series ser = new dev.neoplex.core.rules.Series();
            for (int i = 0; i < Math.min(keys.length, vals.size()); i++) ser.set(keys[i], vals.getDouble(i));
            into.put(k, ser);
        }
    }


    public static PPData load(CompoundTag tag, HolderLookup.Provider registries) {
        PPData d = new PPData();
        CompoundTag p = tag.getCompound("players");
        for (String k : p.getAllKeys()) d.players.put(UUID.fromString(k), PlayerRecord.load(p.getCompound(k)));

        CompoundTag land = tag.getCompound("landPaid");
        for (String k : land.getAllKeys()) d.landPaid.put(k, land.getLong(k));

        CompoundTag w = tag.getCompound("warrants");
        for (String k : w.getAllKeys()) {
            CompoundTag dims = w.getCompound(k);
            Map<String, Integer> m = new HashMap<>();
            for (String dim : dims.getAllKeys()) m.put(dim, dims.getInt(dim));
            d.warrants.put(UUID.fromString(k), m);
        }

        CompoundTag b = tag.getCompound("bounty");
        if (b.hasUUID("target")) d.bountyTarget = b.getUUID("target");
        d.bountyTicksLeft = b.getInt("ticksLeft");
        d.bountyLastStartDay = b.contains("lastDay") ? b.getLong("lastDay") : -1;
        d.lastInterestDay = tag.contains("lastInterestDay") ? tag.getLong("lastInterestDay") : -1;
        d.treasury = tag.getLong("treasury");
        d.issued = tag.getLong("issued");
        d.treasuryStarted = tag.getBoolean("treasuryStarted");
        loadSeries(tag.getCompound("flows"), d.flows);
        for (Tag t : tag.getList("vaults", Tag.TAG_STRING)) d.vaults.add(t.getAsString());
        CompoundTag ct = tag.getCompound("counters");
        for (String name : ct.getAllKeys()) {
            CompoundTag one = ct.getCompound(name);
            Counter cn = new Counter(one.getString("pos"),
                    getKeys(one, "intake"), getKeys(one, "shelf"));
            cn.token = one.getString("token");
            if (one.contains("kind")) cn.kind = one.getString("kind");
            CompoundTag held = one.getCompound("held");
            for (String id : held.getAllKeys()) {
                CompoundTag i = held.getCompound(id);
                var g = new dev.neoplex.core.rules.Hold.Goods();
                g.seen = i.getInt("seen");
                int[] n = i.getIntArray("n");
                long[] until = i.getLongArray("until");
                for (int k = 0; k < Math.min(n.length, until.length); k++) g.lots.add(new dev.neoplex.core.rules.Hold.Lot(n[k], until[k]));
                cn.hold.goods.put(id, g);
            }
            d.counters.put(name, cn);
        }
        CompoundTag at = tag.getCompound("atms");
        for (String k : at.getAllKeys()) {
            CompoundTag one = at.getCompound(k);
            d.atms.put(k, new Atm(one.hasUUID("owner") ? one.getUUID("owner") : null, one.getDouble("fee")));
        }
        CompoundTag wt = tag.getCompound("wanted");
        for (String k : wt.getAllKeys()) d.wanted.put(UUID.fromString(k), wt.getLong(k));
        d.extra = tag.getCompound("extra");
        dev.neoplex.core.gov.Role.loadCustom(d.extra.getCompound("customRoles"));
        CompoundTag ex = tag.getCompound("expectedStock");
        for (String k : ex.getAllKeys()) d.expectedStock.put(k, ex.getLong(k));
        CompoundTag rl = tag.getCompound("roles");
        for (String role : rl.getAllKeys()) {
            List<UUID> ids = new ArrayList<>();
            for (Tag t : rl.getList(role, Tag.TAG_STRING)) ids.add(UUID.fromString(t.getAsString()));
            d.roles.put(role, ids);
        }
        CompoundTag emp = tag.getCompound("employees");
        for (String k : emp.getAllKeys()) d.employees.put(UUID.fromString(k), emp.getString(k));
        for (Tag t : tag.getList("proposals", Tag.TAG_COMPOUND)) d.proposals.add((CompoundTag) t);
        d.nextProposalId = tag.getInt("nextProposalId");
        d.payFactor = tag.contains("payFactor") ? tag.getDouble("payFactor") : 1.0;
        d.lastIndexDay = tag.contains("lastIndexDay") ? tag.getLong("lastIndexDay") : -1;
        CompoundTag tax = tag.getCompound("taxDue");
        for (String k : tax.getAllKeys()) d.taxDue.put(UUID.fromString(k), tax.getDouble(k));
        d.lastTaxDay = tag.contains("lastTaxDay") ? tag.getLong("lastTaxDay") : -1;
        d.lastLandFeeDay = tag.contains("lastLandFeeDay") ? tag.getLong("lastLandFeeDay") : -1;
        CompoundTag sv = tag.getCompound("services");
        for (String k : sv.getAllKeys()) d.services.put(k, sv.getCompound(k));
        loadSeries(tag.getCompound("hourly"), d.hourly);
        loadSeries(tag.getCompound("daily"), d.daily);
        d.lastHistoryHour = tag.contains("lastHistoryHour") ? tag.getLong("lastHistoryHour") : -1;
        for (Tag t : b.getList("past", Tag.TAG_STRING)) d.bountyPastTargets.add(UUID.fromString(t.getAsString()));
        return d;
    }

    private static void putKeys(CompoundTag one, String name, String keys) {
        if (keys == null) return;
        int cut = keys.indexOf(';');
        one.putString(name, cut < 0 ? keys : keys.substring(0, cut));
        if (cut >= 0) one.putString(name + "More", keys.substring(cut + 1));
    }

    private static String getKeys(CompoundTag one, String name) {
        if (!one.contains(name)) return null;
        String k = one.getString(name);
        String more = one.getString(name + "More");
        return more.isEmpty() ? k : k + ";" + more;
    }
}

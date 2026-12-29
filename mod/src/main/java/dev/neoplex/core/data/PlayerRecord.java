package dev.neoplex.core.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Everything the mod remembers about one player. */
public final class PlayerRecord {
    public Status status;
    public Status pendingStatus;      // null when no switch is queued
    public long switchAtMillis;       // wall-clock time the queued switch takes effect
    public long pendingFeePaid;       // joining fee paid for the queued switch, refunded if it is cancelled
    public final java.util.Map<String, Long> purse = new java.util.LinkedHashMap<>(); // coin id -> count, carried without a slot
    public long noticesSeen; // when the player last opened the Status tab
    public final java.util.List<String> notices = new java.util.ArrayList<>(); // "millis|text", newest last, for the menu's Notices
    public boolean cashFirst;         // pay with carried coins before the bank (player preference, set at a bank)
    public boolean debtRevocation;    // the queued switch to Plunderer is because of death debt (cancelled once it's paid)
    public long debt;                 // spurs owed to the government
    public long vanishDebt;           // part of debt from death costs or insurance: it disappears when repaid
    public long ledgerBalance;        // bank balance when the built-in ledger backend is used
    public ListTag keptInventory;     // Protected death: items held until respawn (null = none)
    public int keptXp = -1;           // Protected death: total XP held until respawn
    public String lastName = "";
    public int chartMapId = -1;
    public long lastSeen;             // wall-clock millis the player was last online
    public long workDay = -1;         // epoch day of workMinutes
    public int workMinutes;           // active minutes today (government employees)
    public int paidHours;             // wage hours already counted today
    public boolean diedSinceFee;      // a Protected death since the last protection fee: an unpayable fee becomes debt once
    public int owedHours;             // employee: worked hours not yet paid by whoever hired them
    public int keptLevel = -1;        // Protected death: XP level held until respawn
    public float keptProgress;        // Protected death: XP bar progress held until respawn
    public long feeDay = -1;          // epoch day the protection fee was last charged
    public int freeDays;              // new Settlers: insured days still free
    public final java.util.TreeMap<Long, Integer> activeMinutes = new java.util.TreeMap<>(); // epoch day -> active (not AFK) minutes, last 8 days
    public long lastCarried;          // coins carried when last seen (for the price level's average balance)

    public int activeToday(long today) { return activeMinutes.getOrDefault(today, 0); }

    public int activeLastDays(long today, int days) {
        int sum = 0;
        for (var e : activeMinutes.entrySet()) if (e.getKey() > today - days) sum += e.getValue();
        return sum;
    }

    public PlayerRecord(Status status) {
        this.status = status;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        if (!notices.isEmpty()) {
            net.minecraft.nbt.ListTag nl = new net.minecraft.nbt.ListTag();
            for (String n : notices) nl.add(net.minecraft.nbt.StringTag.valueOf(n));
            t.put("notices", nl);
        }
        if (noticesSeen > 0) t.putLong("noticesSeen", noticesSeen);
        t.putString("status", status.name());
        if (pendingStatus != null) {
            t.putString("pending", pendingStatus.name());
            t.putLong("switchAt", switchAtMillis);
            t.putBoolean("debtRevocation", debtRevocation);
            if (pendingFeePaid > 0) t.putLong("pendingFee", pendingFeePaid);
        }
        if (!purse.isEmpty()) {
            CompoundTag pu = new CompoundTag();
            purse.forEach((k, v) -> { if (v > 0) pu.putLong(k, v); });
            t.put("purse", pu);
        }
        t.putBoolean("cashFirst", cashFirst);
        t.putInt("owedHours", owedHours);
        t.putBoolean("diedSinceFee", diedSinceFee);
        t.putInt("keptLevel", keptLevel);
        t.putFloat("keptProgress", keptProgress);
        t.putLong("feeDay", feeDay);
        if (freeDays > 0) t.putInt("freeDays", freeDays);
        t.putLong("debt", debt);
        t.putLong("vanishDebt", vanishDebt);
        t.putLong("ledger", ledgerBalance);
        if (keptInventory != null) t.put("keptInv", keptInventory);
        t.putInt("keptXp", keptXp);
        t.putString("name", lastName);
        t.putInt("chartMap", chartMapId);
        t.putLong("lastSeen", lastSeen);
        t.putLong("workDay", workDay);
        t.putInt("workMinutes", workMinutes);
        t.putInt("paidHours", paidHours);
        CompoundTag act = new CompoundTag();
        activeMinutes.forEach((d, m) -> act.putInt(Long.toString(d), m));
        t.put("active", act);
        t.putLong("lastCarried", lastCarried);
        return t;
    }

    public static PlayerRecord load(CompoundTag t) {
        PlayerRecord r = new PlayerRecord(Status.parse(t.getString("status"), Status.PLUNDERER));
        net.minecraft.nbt.ListTag nl = t.getList("notices", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < nl.size(); i++) r.notices.add(nl.getString(i));
        r.noticesSeen = t.getLong("noticesSeen");
        if (t.contains("pending")) {
            r.pendingStatus = Status.parse(t.getString("pending"), null);
            r.switchAtMillis = t.getLong("switchAt");
            r.debtRevocation = t.getBoolean("debtRevocation");
            r.pendingFeePaid = t.getLong("pendingFee");
        }
        CompoundTag pu = t.getCompound("purse");
        for (String k : pu.getAllKeys()) if (pu.getLong(k) > 0) r.purse.put(k, pu.getLong(k));
        r.cashFirst = t.getBoolean("cashFirst");
        r.owedHours = t.getInt("owedHours");
        r.diedSinceFee = t.getBoolean("diedSinceFee");
        r.keptLevel = t.contains("keptLevel") ? t.getInt("keptLevel") : -1;
        r.keptProgress = t.getFloat("keptProgress");
        r.feeDay = t.contains("feeDay") ? t.getLong("feeDay") : -1;
        r.freeDays = t.getInt("freeDays");
        r.debt = t.getLong("debt");
        r.vanishDebt = Math.min(r.debt, t.getLong("vanishDebt"));
        r.ledgerBalance = t.getLong("ledger");
        if (t.contains("keptInv", Tag.TAG_LIST)) r.keptInventory = t.getList("keptInv", Tag.TAG_COMPOUND);
        r.keptXp = t.contains("keptXp") ? t.getInt("keptXp") : -1;
        r.lastName = t.getString("name");
        r.chartMapId = t.contains("chartMap") ? t.getInt("chartMap") : -1;
        r.lastSeen = t.getLong("lastSeen");
        r.workDay = t.contains("workDay") ? t.getLong("workDay") : -1;
        r.workMinutes = t.getInt("workMinutes");
        r.paidHours = t.getInt("paidHours");
        CompoundTag act = t.getCompound("active");
        for (String k : act.getAllKeys()) { try { r.activeMinutes.put(Long.parseLong(k), act.getInt(k)); } catch (NumberFormatException ignored) {} }
        r.lastCarried = t.getLong("lastCarried");
        return r;
    }
}

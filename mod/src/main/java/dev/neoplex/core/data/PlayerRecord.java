package dev.neoplex.core.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Everything the mod remembers about one player. */
public final class PlayerRecord {
    public Status status;
    public Status pendingStatus;      // null when no switch is queued
    public long switchAtMillis;       // wall-clock time the queued switch takes effect
    public boolean debtRevocation;    // the queued switch to Plunderer is because of death debt (cancelled once it's paid)
    public long debt;                 // spurs owed to the government
    public long ledgerBalance;        // bank balance when the built-in ledger backend is used
    public ListTag keptInventory;     // Protected death: items held until respawn (null = none)
    public int keptXp = -1;           // Protected death: total XP held until respawn
    public String lastName = "";

    public PlayerRecord(Status status) {
        this.status = status;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("status", status.name());
        if (pendingStatus != null) {
            t.putString("pending", pendingStatus.name());
            t.putLong("switchAt", switchAtMillis);
            t.putBoolean("debtRevocation", debtRevocation);
        }
        t.putLong("debt", debt);
        t.putLong("ledger", ledgerBalance);
        if (keptInventory != null) t.put("keptInv", keptInventory);
        t.putInt("keptXp", keptXp);
        t.putString("name", lastName);
        return t;
    }

    public static PlayerRecord load(CompoundTag t) {
        PlayerRecord r = new PlayerRecord(Status.parse(t.getString("status"), Status.PLUNDERER));
        if (t.contains("pending")) {
            r.pendingStatus = Status.parse(t.getString("pending"), null);
            r.switchAtMillis = t.getLong("switchAt");
            r.debtRevocation = t.getBoolean("debtRevocation");
        }
        r.debt = t.getLong("debt");
        r.ledgerBalance = t.getLong("ledger");
        if (t.contains("keptInv", Tag.TAG_LIST)) r.keptInventory = t.getList("keptInv", Tag.TAG_COMPOUND);
        r.keptXp = t.contains("keptXp") ? t.getInt("keptXp") : -1;
        r.lastName = t.getString("name");
        return r;
    }
}

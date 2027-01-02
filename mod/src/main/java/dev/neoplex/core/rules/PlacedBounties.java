package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.opac.Opac;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Bounties a player or the government places on someone. The money is paid when the bounty is placed and held
 * until a kill claims it; unclaimed or cancelled, it goes back to whoever paid. No money is ever made here.
 */
public final class PlacedBounties {
    private static final String KEY = "placedBounties";
    static final UUID GOV = new UUID(0, 0);

    private static ListTag list(PPData d) {
        if (!d.extra.contains(KEY, Tag.TAG_LIST)) d.extra.put(KEY, new ListTag());
        return d.extra.getList(KEY, Tag.TAG_COMPOUND);
    }

    /** Money held for unclaimed bounties (counted apart from the treasury, banks and coins). */
    public static long held(MinecraftServer server) {
        return PPData.get(server).extra.getLong("bountyHeld");
    }

    private static void addHeld(PPData d, long n) {
        d.extra.putLong("bountyHeld", Math.max(0, d.extra.getLong("bountyHeld") + n));
    }

    /** A player places a bounty, paid from their bank first, then carried coins. */
    public static String placeByPlayer(MinecraftServer server, ServerPlayer placer, ServerPlayer target, long amount) {
        return placeByPlayer(server, placer, target.getUUID(), target.getGameProfile().getName(), amount);
    }

    /** A player places a bounty on any whitelisted player (online or offline), paid from their bank. */
    public static String placeByPlayer(MinecraftServer server, ServerPlayer placer, UUID targetId, String targetName, long amount) {
        String bad = check(server, placer.getUUID(), targetId, amount);
        if (bad == null) bad = dev.neoplex.core.bank.BankService.refuse(server, placer.getUUID(), "place bounties");
        if (bad != null) return bad;
        if (!Payments.tryCharge(server, placer, amount, Treasury.BOUNTY_HELD, targetName)) return "Your bank doesn't have " + Economies.fmt(amount) + ". Bounties are paid from the bank.";
        PPData d = PPData.get(server);
        d.treasury -= amount; // tryCharge handed it to the treasury; it is held instead
        add(server, d, placer.getUUID(), targetId, targetName, amount);
        announce(server, placer.getGameProfile().getName() + " put a " + Economies.fmt(amount) + " bounty on " + targetName + ".");
        return "Bounty placed. Unclaimed after " + Config.PLACED_BOUNTY_HOURS.get() + " hours, it comes back to you.";
    }

    /** The government places a bounty, paid from the treasury, within a daily limit. */
    public static String placeByGovernment(MinecraftServer server, String official, UUID officialId, ServerPlayer target, long amount) {
        return placeByGovernment(server, official, officialId, target.getUUID(), target.getGameProfile().getName(), amount);
    }

    /** The government places a bounty on any whitelisted player (online or offline), paid from the treasury. */
    public static String placeByGovernment(MinecraftServer server, String official, UUID officialId, UUID targetId, String targetName, long amount) {
        String bad = check(server, officialId, targetId, amount);
        if (bad != null) return bad;
        PPData d = PPData.get(server);
        long day = System.currentTimeMillis() / 86_400_000L;
        if (d.extra.getLong("govBountyDay") != day) { d.extra.putLong("govBountyDay", day); d.extra.putLong("govBountyToday", 0); }
        long left = governmentLeft(server);
        if (amount > left) return "The government can place only " + Economies.fmt(Math.max(0, left)) + " more in bounties today.";
        if (d.treasury < amount) return "The treasury doesn't have " + Economies.fmt(amount) + ".";
        d.treasury -= amount;
        d.extra.putLong("govBountyToday", d.extra.getLong("govBountyToday") + amount);
        CompoundTag b = add(server, d, GOV, targetId, targetName, amount);
        b.putUUID("official", officialId);
        dev.neoplex.core.market.Warehouse.log(server, "[bounty] " + official + " placed a government bounty of " + amount + " on " + targetName);
        announce(server, "The government put a " + Economies.fmt(amount) + " bounty on " + targetName + " (placed by " + official + ").");
        return "Government bounty placed.";
    }

    /** What the government may still put on people today. */
    public static long governmentLeft(MinecraftServer server) {
        PPData d = PPData.get(server);
        boolean today = d.extra.getLong("govBountyDay") == System.currentTimeMillis() / 86_400_000L;
        return Math.max(0, Config.GOV_BOUNTY_DAILY_MAX.get() - (today ? d.extra.getLong("govBountyToday") : 0));
    }

    private static String check(MinecraftServer server, UUID placer, UUID targetId, long amount) {
        if (targetId.equals(placer)) return "You can't put a bounty on yourself.";
        if (amount < Config.PLACED_BOUNTY_MIN.get()) return "A bounty is at least " + Economies.fmt(Config.PLACED_BOUNTY_MIN.get()) + ".";
        return null;
    }

    private static CompoundTag add(MinecraftServer server, PPData d, UUID placer, UUID targetId, String targetName, long amount) {
        CompoundTag b = new CompoundTag();
        b.putUUID("placer", placer);
        b.putUUID("target", targetId);
        b.putString("targetName", targetName);
        b.putLong("amount", amount);
        b.putLong("expires", System.currentTimeMillis() + Config.PLACED_BOUNTY_HOURS.get() * 3_600_000L);
        list(d).add(b);
        addHeld(d, amount);
        Treasury.flow(server, Treasury.BOUNTY_HELD, amount);
        d.setDirty();
        return b;
    }

    /** Cancels the caller's own bounties on a target (or the government's, for an official with the enforce power). */
    public static String cancel(MinecraftServer server, UUID who, boolean government, UUID target) {
        if (CombatTracker.isTagged(target)) return "You can't cancel a bounty while its target is in a fight.";
        PPData d = PPData.get(server);
        ListTag l = list(d);
        long back = 0;
        for (int i = l.size() - 1; i >= 0; i--) {
            CompoundTag b = l.getCompound(i);
            if (!b.getUUID("target").equals(target)) continue;
            UUID placer = b.getUUID("placer");
            if (government ? !placer.equals(GOV) : !placer.equals(who)) continue;
            back += b.getLong("amount");
            refund(server, d, b);
            l.remove(i);
        }
        d.setDirty();
        return back == 0 ? "No bounty of yours on that player." : "Bounty cancelled; " + Economies.fmt(back) + " refunded.";
    }

    private static void refund(MinecraftServer server, PPData d, CompoundTag b) {
        long n = b.getLong("amount");
        addHeld(d, -n);
        UUID placer = b.getUUID("placer");
        if (placer.equals(GOV)) d.treasury += n;
        else {
            long put = dev.neoplex.core.economy.Statement.credit(server, placer, dev.neoplex.core.economy.Statement.Kind.REFUND, n, 0, "Bounty on " + b.getString("targetName"));
            if (put < n) d.treasury += n - put; // never silently destroy overflow at bank cap
        }
        Treasury.flow(server, Treasury.BOUNTY_HELD, -n);
    }

    /** Hourly or so: unclaimed bounties past their time go back to whoever paid. */
    public static void expire(MinecraftServer server) {
        PPData d = PPData.get(server);
        ListTag l = list(d);
        long now = System.currentTimeMillis();
        for (int i = l.size() - 1; i >= 0; i--) {
            CompoundTag b = l.getCompound(i);
            if (b.getLong("expires") > now) continue;
            refund(server, d, b);
            l.remove(i);
            d.setDirty();
        }
    }

    /** A kill claims every bounty on the victim that the killer may claim. */
    public static void onDeath(MinecraftServer server, ServerPlayer victim, UUID killer) {
        if (killer == null || killer.equals(victim.getUUID())) return;
        PPData d = PPData.get(server);
        ListTag l = list(d);
        long won = 0;
        boolean changed = false;
        for (int i = l.size() - 1; i >= 0; i--) {
            CompoundTag b = l.getCompound(i);
            if (!b.getUUID("target").equals(victim.getUUID())) continue;
            UUID placer = b.contains("official") ? b.getUUID("official") : b.getUUID("placer");
            if (killer.equals(placer) || Opac.sameParty(server, killer, placer) || Opac.sameParty(server, killer, victim.getUUID())) continue;
            long n = b.getLong("amount");
            addHeld(d, -n);
            Treasury.flow(server, Treasury.BOUNTY_HELD, -n);
            long put = dev.neoplex.core.economy.Statement.credit(server, killer, dev.neoplex.core.economy.Statement.Kind.BOUNTY, n);
            if (put < n) d.treasury += n - put;
            Treasury.flow(server, Treasury.BOUNTY, put);
            won += put;
            l.remove(i);
            changed = true;
        }
        if (changed) d.setDirty();
        if (won == 0) return;
        ServerPlayer k = server.getPlayerList().getPlayer(killer);
        announce(server, (k != null ? k.getGameProfile().getName() : "Someone") + " claimed " + Economies.fmt(won) + " in bounties on " + victim.getGameProfile().getName() + ".");
    }

    /** What this player has put on people and nobody has claimed yet: name to amount. */
    public static java.util.Map<String, Long> by(MinecraftServer server, UUID placer) {
        java.util.Map<String, Long> out = new java.util.TreeMap<>();
        for (Tag t : list(PPData.get(server))) {
            CompoundTag b = (CompoundTag) t;
            if (b.getUUID("placer").equals(placer)) out.merge(b.getString("targetName"), b.getLong("amount"), Long::sum);
        }
        return out;
    }

    public static java.util.Map<String, Long> byGovernment(MinecraftServer server) { return by(server, GOV); }

    /** Lines for /bounty. */
    public static java.util.List<String> describe(MinecraftServer server) {
        java.util.Map<String, Long> by = new java.util.TreeMap<>();
        for (Tag t : list(PPData.get(server))) {
            CompoundTag b = (CompoundTag) t;
            by.merge(b.getString("targetName"), b.getLong("amount"), Long::sum);
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        by.forEach((n, a) -> out.add("Placed bounty on " + n + ": " + Economies.fmt(a)));
        return out;
    }

    private static void announce(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Theme.msg(text), false);
    }

    private PlacedBounties() {}
}

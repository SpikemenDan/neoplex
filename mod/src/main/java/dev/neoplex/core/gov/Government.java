package dev.neoplex.core.gov;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.Warehouse;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

/**
 * Government roles, employees and wages. Only Protected players hold roles, one role each; a holder who becomes a
 * Plunderer loses the role and a special election is announced. Employees are hired by the minister (or the
 * President) and paid from the treasury for each active hour, scaled by the price index.
 */
public final class Government {
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    private static final Map<UUID, Long> LAST_MOVE = new HashMap<>();

    public static Role roleOf(MinecraftServer server, UUID id) {
        for (var e : PPData.get(server).roles.entrySet()) if (e.getValue().contains(id)) return Role.parse(e.getKey());
        return null;
    }

    public static boolean has(MinecraftServer server, UUID id, Role... roles) {
        Role r = roleOf(server, id);
        if (r == null) return false;
        for (Role x : roles) if (x == r) return true;
        return false;
    }

    public static List<UUID> holders(MinecraftServer server, Role role) {
        return PPData.get(server).roles.getOrDefault(role.name(), List.of());
    }

    /** Officials and employees may build and open containers on government land. */
    public static boolean worksOnGovLand(ServerPlayer p, net.minecraft.core.BlockPos pos) {
        if (!Config.GOV_LAND_ACCESS.get()) return false;
        return works(p.getServer(), p.getUUID()) && dev.neoplex.core.opac.Opac.isGovernmentLand(p.serverLevel(), pos);
    }

    /** An official or an employee. */
    public static boolean works(MinecraftServer server, UUID id) { return roleOf(server, id) != null || PPData.get(server).employees.containsKey(id); }

    /** True if the player's role has this power. */
    public static boolean can(MinecraftServer server, UUID id, Role.Perm perm) {
        Role r = roleOf(server, id);
        return r != null && (perm == Role.Perm.HIRE ? canHire(r) : r.can(perm));
    }

    /** Everyone whose role has this power (for alarms and warrants). */
    public static List<UUID> holdersWith(MinecraftServer server, Role.Perm perm) {
        List<UUID> out = new ArrayList<>();
        for (var e : PPData.get(server).roles.entrySet()) {
            Role r = Role.parse(e.getKey());
            if (r != null && (perm == Role.Perm.HIRE ? canHire(r) : r.can(perm))) out.addAll(e.getValue());
        }
        return out;
    }

    /** Admin removes a custom role: its holders lose it and the employees they hired are let go. */
    public static String deleteRole(MinecraftServer server, String id) {
        Role r = Role.parse(id);
        if (r == null) return "No role called " + id + ".";
        if (!r.custom) return r.pretty + " is built in and can't be removed.";
        PPData d = PPData.get(server);
        for (UUID u : new ArrayList<>(d.roles.getOrDefault(r.name(), List.of()))) remove(server, u, "the role was removed");
        d.roles.remove(r.name());
        d.employees.values().removeIf(v -> v.equals(r.name()));
        Role.delete(r.name());
        d.setDirty();
        Warehouse.log(server, "[gov] role removed: " + r.pretty);
        return r.pretty + " was removed.";
    }

    /**
     * The Treasurer took over the built-in Economist's work: an old world's Economist gets a free Treasurer seat, or else the role
     * ends. Changes a justice already approved stay with the person they name. A custom role with that id is left alone.
     */
    public static boolean retireEconomist(MinecraftServer server) {
        final String old = "ECONOMIST", now = Role.TREASURER.name();
        boolean changed = false;
        for (var list : List.of(Config.ROLE_SEATS, Config.HIRING_ROLES, Config.ROLE_WAGES)) {
            List<String> kept = new ArrayList<>(list.get());
            if (kept.removeIf(e -> e.split("=", 2)[0].trim().equalsIgnoreCase(old))) { list.set(kept); changed = true; }
        }
        PPData d = PPData.get(server);
        if (Role.parse(old) != null) return changed;
        List<UUID> economists = d.roles.remove(old);
        if (economists != null) {
            changed = true;
            List<UUID> seats = d.roles.computeIfAbsent(now, k -> new ArrayList<>());
            for (UUID id : economists) {
                boolean moves = seats.size() < seats(Role.TREASURER);
                if (moves) seats.add(id);
                else d.extra.getCompound("roleSince").remove(id.toString());
                String line = "[gov] Economist and Treasurer are one role now: " + d.player(id).lastName + (moves ? " is the Treasurer" : " is no longer Economist, the Treasurer keeps the seat");
                Warehouse.log(server, line);
                dev.neoplex.core.NeoplexCore.LOGGER.info(line);
            }
        }
        for (var e : d.employees.entrySet()) if (e.getValue().equals(old)) { e.setValue(now); changed = true; }
        return changed;
    }

    /** Admin assigns an election winner. Returns an error message or null. */
    public static String assign(MinecraftServer server, Role role, UUID id, String name) {
        PPData d = PPData.get(server);
        Role current = roleOf(server, id);
        if (current != null && current != role) return name + " already holds " + current.pretty + ". One role per person.";
        List<UUID> ids = d.roles.computeIfAbsent(role.name(), k -> new ArrayList<>());
        if (ids.contains(id)) return name + " already holds that role.";
        if (ids.size() >= seats(role)) { UUID out = ids.remove(0); d.extra.getCompound("roleSince").remove(out.toString()); } // the newest winner replaces the oldest holder
        ids.add(id);
        startTerm(d, id);
        d.employees.remove(id);
        d.setDirty();
        announce(server, name + " is now " + role.pretty + ".");
        Warehouse.log(server, "[gov] " + name + " assigned " + role.pretty);
        return null;
    }

    public static boolean remove(MinecraftServer server, UUID id, String why) {
        PPData d = PPData.get(server);
        Role r = roleOf(server, id);
        if (r == null) return false;
        d.roles.get(r.name()).remove(id);
        d.extra.getCompound("roleSince").remove(id.toString());
        d.setDirty();
        String name = d.player(id).lastName;
        announce(server, name + " is no longer " + r.pretty + " (" + why + "). A special election is needed.");
        Warehouse.log(server, "[gov] " + name + " lost " + r.pretty + ": " + why);
        return true;
    }

    /** Called whenever a player's status changes. */
    public static void onStatusChanged(MinecraftServer server, UUID id, Status now) {
        // Everyone can hold office and government jobs, Settlers and Drifters alike (user 2026-12-23), so nothing changes.
    }


    // ---- Config-driven role rules ----

    static int lookup(List<? extends String> list, String key, int fallback) {
        for (String e : list) {
            int i = e.indexOf('=');
            if (i > 0 && e.substring(0, i).trim().equalsIgnoreCase(key)) {
                try { return Integer.parseInt(e.substring(i + 1).trim()); } catch (NumberFormatException ignored) {}
            }
        }
        return fallback;
    }

    public static int seats(Role r) {
        if (r.custom) return Math.max(1, r.customSeats);
        return Math.max(1, lookup(Config.ROLE_SEATS.get(), r.name(), r.seats));
    }

    public static boolean canHire(Role r) {
        if (r == null) return false;
        if (r.custom) return r.can(Role.Perm.HIRE);
        return Config.HIRING_ROLES.get().stream().anyMatch(x -> x.trim().equalsIgnoreCase(r.name()));
    }

    public static long roleWage(MinecraftServer server, Role r) {
        long base = r.custom ? r.customWage : lookup(Config.ROLE_WAGES.get(), r.name(), 0);
        return Math.round(base * PPData.get(server).payFactor);
    }

    // ---- Terms ----

    private static void startTerm(PPData d, UUID id) {
        long now = System.currentTimeMillis();
        if (!d.extra.contains("govStart")) d.extra.putLong("govStart", now);
        CompoundTag since = d.extra.getCompound("roleSince");
        since.putLong(id.toString(), now);
        d.extra.put("roleSince", since);
        CompoundTag notified = d.extra.getCompound("termNotified");
        notified.remove(id.toString());
        d.extra.put("termNotified", notified);
    }

    // ---- Employees ----

    public static String hire(MinecraftServer server, UUID boss, UUID id, String name) {
        PPData d = PPData.get(server);
        Role r = roleOf(server, boss);
        if (r == null) return "Only the government can hire.";
        if (roleOf(server, id) != null) return name + " already holds an elected role.";
        if (!canHire(r)) return r.pretty + " can't hire employees.";
        d.employees.put(id, r.name());
        d.setDirty();
        Warehouse.log(server, "[gov] " + d.player(boss).lastName + " (" + r.pretty + ") hired " + name);
        return null;
    }

    public static boolean fire(MinecraftServer server, UUID id) {
        PPData d = PPData.get(server);
        boolean was = d.employees.remove(id) != null;
        if (was) { d.setDirty(); dev.neoplex.core.building.Buildings.dropManager(server, id); }
        return was;
    }

    public static long wageNow(MinecraftServer server) {
        return Math.round(Config.WAGE_BASE.get() * PPData.get(server).payFactor);
    }

    /** Once a minute: counts active minutes (online and moved recently) and pays a wage for each full hour. */
    public static void minute(MinecraftServer server) {
        PPData d = PPData.get(server);
        long now = System.currentTimeMillis();
        long today = now / 86_400_000L;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            PlayerRecord r = d.player(id);
            r.lastSeen = now;
            Vec3 pos = p.position(), last = LAST_POS.put(id, pos);
            if (last == null || last.distanceToSqr(pos) > 1) LAST_MOVE.put(id, now);
            boolean active = now - LAST_MOVE.getOrDefault(id, now) < Config.AFK_MINUTES.get() * 60_000L;
            if (active && !p.isSpectator()) { // played time: daily sales limit and who counts as active for the price level
                r.activeMinutes.merge(today, 1, Integer::sum);
                while (!r.activeMinutes.isEmpty() && r.activeMinutes.firstKey() < today - 8) r.activeMinutes.pollFirstEntry();
            }
            r.lastCarried = dev.neoplex.core.economy.Economies.get().carried(p);
            Role official = roleOf(server, id);
            boolean employee = d.employees.containsKey(id);
            if ((official == null && !employee) || !active) continue;
            if (r.workDay != today) { r.workDay = today; r.workMinutes = 0; r.paidHours = 0; }
            r.workMinutes++;
            if (r.workMinutes / 60 > r.paidHours && r.paidHours < Config.WAGE_MAX_HOURS.get()) {
                r.paidHours++;
                if (official != null) { // elected officials are paid automatically by the treasury
                    long wage = roleWage(server, official);
                    long paid = wage > 0 ? Treasury.payOut(server, Treasury.WAGES, id, wage) : 0;
                    if (wage > 0) {
                        if (paid > 0) dev.neoplex.core.Notify.bar(p, official.pretty + " pay: +" + Economies.fmt(paid));
                        else p.sendSystemMessage(dev.neoplex.core.Theme.msg("The treasury couldn't pay you this hour."));
                    }
                } else { // employees are paid by whoever hired them, with /gov payroll
                    r.owedHours++;
                    Role boss = Role.parse(d.employees.get(id));
                    dev.neoplex.core.Notify.bar(p, "An hour of government work (" + r.owedHours + " unpaid, "
                            + (boss != null ? "the " + boss.pretty : "your boss") + " pays)");
                }
            }
        }
        d.setDirty();
    }

    /** A hirer pays an employee's unpaid hours from the treasury, if that comes to no more than {@code most}. */
    public static String payroll(MinecraftServer server, ServerPlayer payer, UUID id, long most) {
        PPData d = PPData.get(server);
        String hiredBy = d.employees.get(id);
        if (hiredBy == null) return "That player isn't a government employee.";
        Role mine = payer == null ? null : roleOf(server, payer.getUUID());
        if (payer != null && !payer.hasPermissions(2) && (mine == null || !mine.name().equals(hiredBy)))
            return "Only the " + (Role.parse(hiredBy) != null ? Role.parse(hiredBy).pretty : "official") + " who hired them can pay them.";
        PlayerRecord r = d.player(id);
        if (r.owedHours <= 0) return r.lastName + " has no unpaid hours.";
        long amount = wageNow(server) * r.owedHours;
        if (amount > most) return r.lastName + " is owed " + Economies.fmt(amount) + " now. Nothing was paid.";
        long paid = Treasury.payOut(server, Treasury.WAGES, id, amount);
        int hours = r.owedHours;
        if (paid >= amount) r.owedHours = 0;
        else r.owedHours = (int) Math.max(0, hours - paid / Math.max(1, wageNow(server)));
        d.setDirty();
        String who = payer == null ? "Admin" : payer.getGameProfile().getName();
        Warehouse.log(server, "[gov] " + who + " paid " + r.lastName + " " + paid + " for " + hours + " hour(s)");
        ServerPlayer e = server.getPlayerList().getPlayer(id);
        dev.neoplex.core.Notify.bar(e, who + " paid you " + Economies.fmt(paid) + " for government work");
        return "Paid " + r.lastName + " " + Economies.fmt(paid) + " for " + hours + " hour(s)" + (paid < amount ? " (the treasury couldn't cover all of it)." : ".");
    }

    public static String payrollList(MinecraftServer server, ServerPlayer payer) {
        PPData d = PPData.get(server);
        Role mine = payer == null ? null : roleOf(server, payer.getUUID());
        StringBuilder b = new StringBuilder();
        d.employees.forEach((id, role) -> {
            if (payer != null && !payer.hasPermissions(2) && (mine == null || !mine.name().equals(role))) return;
            b.append("\n ").append(d.player(id).lastName).append(": ").append(d.player(id).owedHours).append(" unpaid hour(s)");
        });
        return b.isEmpty() ? "No employees of yours." : "Your employees (wage " + Economies.fmt(wageNow(server)) + " an hour):" + b;
    }

    public static void forget(UUID id) {
        LAST_POS.remove(id);
        LAST_MOVE.remove(id);
    }

    public static void announce(MinecraftServer server, String msg) {
        server.getPlayerList().broadcastSystemMessage(dev.neoplex.core.Theme.msg("").append(dev.neoplex.core.Theme.accent("Government · ")).append(Component.literal(msg)), false);
    }

    private Government() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        LAST_POS.clear();
        LAST_MOVE.clear();
    }
}

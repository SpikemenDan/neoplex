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

    /** Admin assigns an election winner. Returns an error message or null. */
    public static String assign(MinecraftServer server, Role role, UUID id, String name) {
        PPData d = PPData.get(server);
        if (d.player(id).status != Status.PROTECTED) return name + " isn't Protected. Only Protected players can hold a role.";
        Role current = roleOf(server, id);
        if (current != null && current != role) return name + " already holds " + current.pretty + ". One role per person.";
        List<UUID> ids = d.roles.computeIfAbsent(role.name(), k -> new ArrayList<>());
        if (ids.contains(id)) return name + " already holds that role.";
        if (ids.size() >= role.seats) ids.remove(0); // the newest winner replaces the oldest holder
        ids.add(id);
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
        d.setDirty();
        String name = d.player(id).lastName;
        announce(server, name + " is no longer " + r.pretty + " (" + why + "). A special election is needed.");
        Warehouse.log(server, "[gov] " + name + " lost " + r.pretty + ": " + why);
        return true;
    }

    /** Called whenever a player's status changes. */
    public static void onStatusChanged(MinecraftServer server, UUID id, Status now) {
        if (now == Status.PROTECTED) return;
        remove(server, id, "became a Rogue");
    }

    // ---- Employees ----

    public static String hire(MinecraftServer server, UUID boss, UUID id, String name) {
        PPData d = PPData.get(server);
        Role r = roleOf(server, boss);
        if (r == null) return "Only the government can hire.";
        if (roleOf(server, id) != null) return name + " already holds an elected role.";
        d.employees.put(id, r.name());
        d.setDirty();
        Warehouse.log(server, "[gov] " + d.player(boss).lastName + " (" + r.pretty + ") hired " + name);
        return null;
    }

    public static boolean fire(MinecraftServer server, UUID id) {
        PPData d = PPData.get(server);
        boolean was = d.employees.remove(id) != null;
        if (was) d.setDirty();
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
            if (!d.employees.containsKey(id) || !active) continue;
            if (r.workDay != today) { r.workDay = today; r.workMinutes = 0; r.paidHours = 0; }
            r.workMinutes++;
            if (r.workMinutes / 60 > r.paidHours && r.paidHours < Config.WAGE_MAX_HOURS.get()) {
                r.paidHours++;
                long wage = wageNow(server);
                long paid = Treasury.payOut(server, Treasury.WAGES, id, wage);
                p.sendSystemMessage(dev.neoplex.core.Theme.msg(paid > 0 ? "Government wage: " + Economies.fmt(paid) + " for an hour's work."
                        : "The treasury couldn't pay your wage this hour."));
            }
        }
        d.setDirty();
    }

    public static void forget(UUID id) {
        LAST_POS.remove(id);
        LAST_MOVE.remove(id);
    }

    public static void announce(MinecraftServer server, String msg) {
        server.getPlayerList().broadcastSystemMessage(dev.neoplex.core.Theme.msg("").append(dev.neoplex.core.Theme.accent("Government · ")).append(Component.literal(msg)), false);
    }

    private Government() {}
}

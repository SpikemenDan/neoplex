package dev.neoplex.core.gov;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.opac.Opac;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Government service areas: exact boxes (a station, a road, a building) inside safe zones. Each has a rule per
 * status: free, pay or banned. Protected ride free by default; Plunderers pay. Fees only apply inside safe zones, so
 * a line running through plunder land charges nothing there (and isn't protected there either).
 * <ul>
 *   <li>train: sitting in a vehicle in the area charges the fare once per ride; banned or unable to pay = dismounted.</li>
 *   <li>road: entering needs a pass (1 hour); banned or unable to pay = pushed back and dismounted.</li>
 *   <li>service: a fee per entry; banned or unable to pay = pushed back.</li>
 * </ul>
 */
public final class Services {
    public static final String TRAIN = "train", ROAD = "road", SERVICE = "service", IMPOUND = "impound";
    public static final String FREE = "free", PAY = "pay", BANNED = "banned";

    private static final Map<UUID, Set<String>> INSIDE = new HashMap<>();
    private static final Map<UUID, Set<String>> RIDING = new HashMap<>();
    private static final Map<UUID, Vec3> LAST_OUTSIDE = new HashMap<>();

    public static CompoundTag create(String name, String type, ServerLevel level, BlockPos a, BlockPos b) {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putString("type", type);
        t.putString("dim", level.dimension().location().toString());
        t.putInt("x1", Math.min(a.getX(), b.getX())); t.putInt("y1", Math.min(a.getY(), b.getY())); t.putInt("z1", Math.min(a.getZ(), b.getZ()));
        t.putInt("x2", Math.max(a.getX(), b.getX())); t.putInt("y2", Math.max(a.getY(), b.getY())); t.putInt("z2", Math.max(a.getZ(), b.getZ()));
        t.putString("protected", FREE);
        t.putString("plunderer", PAY);
        t.putLong("fee", -1);
        return t;
    }

    public static long fee(CompoundTag t) {
        long f = t.getLong("fee");
        if (f >= 0) return f;
        return switch (t.getString("type")) {
            case TRAIN -> Config.TRAIN_FARE.get();
            case ROAD -> Config.ROAD_PASS.get();
            default -> Config.SERVICE_FEE.get();
        };
    }

    public static String rule(CompoundTag t, Status s) {
        return t.getString(s == Status.PROTECTED ? "protected" : "plunderer");
    }

    static boolean contains(CompoundTag t, ServerPlayer p) {
        if (!p.level().dimension().location().toString().equals(t.getString("dim"))) return false;
        BlockPos b = p.blockPosition();
        return b.getX() >= t.getInt("x1") && b.getX() <= t.getInt("x2") && b.getY() >= t.getInt("y1") - 1 && b.getY() <= t.getInt("y2") + 1
                && b.getZ() >= t.getInt("z1") && b.getZ() <= t.getInt("z2");
    }

    public static String describe(CompoundTag t) {
        return String.format(Locale.ROOT, "%s (%s) %d %d %d to %d %d %d, fee %s, Settler %s, Drifters %s",
                t.getString("name"), t.getString("type"), t.getInt("x1"), t.getInt("y1"), t.getInt("z1"),
                t.getInt("x2"), t.getInt("y2"), t.getInt("z2"), Economies.fmt(fee(t)), t.getString("protected"), t.getString("plunderer"));
    }

    /** Once a second. */
    public static void tick(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (d.services.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator() || p.isCreative()) continue;
            UUID id = p.getUUID();
            Set<String> was = INSIDE.computeIfAbsent(id, k -> new HashSet<>());
            Set<String> riding = RIDING.computeIfAbsent(id, k -> new HashSet<>());
            Set<String> now_in = new HashSet<>();
            boolean safe = Opac.isSafeZone(p.serverLevel(), p.blockPosition());
            boolean pushed = false;
            Status status = d.player(id).status;
            for (CompoundTag t : d.services.values()) {
                if (!contains(t, p)) continue;
                if (IMPOUND.equals(t.getString("type"))) continue; // impound lots charge nothing on entry
                String name = t.getString("name");
                now_in.add(name);
                if (!safe) continue; // fees only apply inside safe zones
                String rule = rule(t, status);
                long fee = fee(t);
                switch (t.getString("type")) {
                    case TRAIN -> {
                        if (p.getVehicle() == null) { riding.remove(name); break; }
                        if (riding.contains(name) || rule.equals(FREE)) { riding.add(name); break; }
                        if (rule.equals(PAY) && Payments.tryCharge(server, p, fee, Treasury.FEES)) {
                            riding.add(name);
                            p.sendSystemMessage(dev.neoplex.core.Theme.msg("You're not insured, so the train fare at " + name + " is " + Economies.fmt(fee) + "."));
                        } else {
                            p.stopRiding();
                            p.sendSystemMessage(dev.neoplex.core.Theme.msg(rule.equals(BANNED) ? "Only insured players can ride the " + name + " line."
                                    : "You can't afford the " + Economies.fmt(fee) + " fare for " + name + "."));
                        }
                    }
                    case ROAD -> {
                        if (rule.equals(FREE)) break;
                        String key = id + "|" + name;
                        CompoundTag passes = d.extra.getCompound("roadPasses"); // saved, so a restart doesn't charge again
                        if (passes.getLong(key) > now) break;
                        if (rule.equals(PAY) && Payments.tryCharge(server, p, fee, Treasury.FEES)) {
                            passes.putLong(key, now + Config.ROAD_PASS_MINUTES.get() * 60_000L);
                            passes.getAllKeys().removeIf(k -> passes.getLong(k) < now);
                            d.extra.put("roadPasses", passes);
                            d.setDirty();
                            p.sendSystemMessage(dev.neoplex.core.Theme.msg("You're not insured, so a road pass for " + name + " costs " + Economies.fmt(fee) + ", good for "
                                    + Config.ROAD_PASS_MINUTES.get() + " minutes."));
                        } else {
                            pushed = true;
                            p.sendSystemMessage(dev.neoplex.core.Theme.msg(rule.equals(BANNED) ? "Only insured players can use " + name + "."
                                    : "You need " + Economies.fmt(fee) + " for a pass to use " + name + "."));
                        }
                    }
                    default -> {
                        if (was.contains(name) || rule.equals(FREE)) break;
                        if (rule.equals(PAY) && Payments.tryCharge(server, p, fee, Treasury.FEES)) {
                            p.sendSystemMessage(dev.neoplex.core.Theme.msg("You're not insured, so entry to " + name + " costs " + Economies.fmt(fee) + "."));
                        } else {
                            pushed = true;
                            p.sendSystemMessage(dev.neoplex.core.Theme.msg(rule.equals(BANNED) ? "Only insured players can enter " + name + "."
                                    : "You need " + Economies.fmt(fee) + " to enter " + name + "."));
                        }
                    }
                }
            }
            if (pushed) {
                now_in.clear();
                p.stopRiding();
                Vec3 back = LAST_OUTSIDE.get(id);
                if (back != null) p.teleportTo(back.x, back.y, back.z);
            } else if (now_in.isEmpty() || !safe) {
                LAST_OUTSIDE.put(id, p.position());
            }
            riding.retainAll(now_in);
            INSIDE.put(id, now_in);
        }
    }

    public static void forget(UUID id) {
        INSIDE.remove(id);
        RIDING.remove(id);
        LAST_OUTSIDE.remove(id);
    }

    private Services() {}
}

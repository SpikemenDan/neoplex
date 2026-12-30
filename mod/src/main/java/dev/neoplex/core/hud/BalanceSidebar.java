package dev.neoplex.core.hud;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.economy.Economies;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A per-player scoreboard sidebar with that player's own money. Sent as packets straight to each client,
 * so it never touches the real scoreboard and players see only their own numbers. No client mod needed.
 */
public final class BalanceSidebar {
    private static final String OBJ = "neoplex_money";
    private static final Scoreboard DUMMY = new Scoreboard();
    private static final Objective OBJECTIVE = new Objective(DUMMY, OBJ, ObjectiveCriteria.DUMMY,
            Component.literal("Neoplex").withStyle(dev.neoplex.core.Theme.ACCENT.withBold(true)),
            ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
    private static final Map<UUID, String> LAST = new HashMap<>();

    /** Called about once a second. */
    public static void tick(MinecraftServer server) {
        boolean on = Config.BALANCE_SIDEBAR.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (dev.neoplex.core.net.Network.hasDisplay(p)) { // their game draws the status display: no sidebar
                if (LAST.containsKey(p.getUUID()) && !LAST.get(p.getUUID()).startsWith("display:"))
                    p.connection.send(new ClientboundSetObjectivePacket(OBJECTIVE, ClientboundSetObjectivePacket.METHOD_REMOVE));
                send(p);
                continue;
            }
            if (!on) {
                if (LAST.remove(p.getUUID()) != null) p.connection.send(new ClientboundSetObjectivePacket(OBJECTIVE, ClientboundSetObjectivePacket.METHOD_REMOVE));
                continue;
            }
            PlayerRecord r = PPData.get(server).player(p.getUUID());
            String bank = "Bank: " + Economies.fmt(Economies.get().bank(p.getUUID()));
            String carried = "Cash: " + Economies.fmt(Economies.get().carried(p));
            String debt = r.debt > 0 ? "Debt: " + Economies.fmt(r.debt) : "";
            String status = r.status.pretty() + (r.pendingStatus != null ? " (changing)" : "");
            String key = bank + carried + debt + status;
            if (key.equals(LAST.get(p.getUUID()))) continue;
            if (!LAST.containsKey(p.getUUID())) {
                p.connection.send(new ClientboundSetObjectivePacket(OBJECTIVE, ClientboundSetObjectivePacket.METHOD_ADD));
                p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, OBJECTIVE));
            }
            LAST.put(p.getUUID(), key);
            line(p, "a", 4, Component.literal(status).withStyle(r.status.name().equals("PROTECTED") ? ChatFormatting.GREEN : ChatFormatting.RED));
            line(p, "b", 3, Component.literal(bank).withStyle(dev.neoplex.core.Theme.ACCENT));
            line(p, "c", 2, Component.literal(carried).withStyle(ChatFormatting.WHITE));
            if (!debt.isEmpty()) line(p, "d", 1, Component.literal(debt).withStyle(ChatFormatting.RED));
            else p.connection.send(new ClientboundResetScorePacket("d", OBJ));
        }
    }

    private static void send(ServerPlayer p) {
        var st = display(p, PPData.get(p.getServer()).player(p.getUUID()));
        String k = "display:" + st;
        if (!k.equals(LAST.get(p.getUUID()))) { LAST.put(p.getUUID(), k); dev.neoplex.core.net.Network.send(p, st); }
        dev.neoplex.core.net.OutskirtsNamePayload.update(p);
    }

    /** The chunk each player was in, so walking into another one shows right away instead of up to a second later. */
    private static final Map<UUID, String> CHUNK = new HashMap<>();

    public static boolean crossedChunk(ServerPlayer p) {
        String at = p.serverLevel().dimension().location() + "|" + p.chunkPosition().toLong();
        String was = CHUNK.put(p.getUUID(), at);
        return was != null && !was.equals(at);
    }

    /** Updates this player's display now, once the first update has set it up. */
    public static void show(ServerPlayer p) {
        String last = LAST.get(p.getUUID());
        if (last != null && last.startsWith("display:") && dev.neoplex.core.net.Network.hasDisplay(p)) send(p);
    }

    /** The land's name where the player stands, or "Rogue Lands" for unclaimed land. */
    public static String place(ServerPlayer p) {
        var claim = dev.neoplex.core.opac.Opac.api(p.getServer()).getServerClaimsManager().get(p.serverLevel().dimension().location(), p.blockPosition());
        return claim == null ? "Rogue Lands" : dev.neoplex.core.land.LandNames.name(p.getServer(), claim);
    }

    static dev.neoplex.core.net.StatusPayload display(ServerPlayer p, PlayerRecord r) {
        boolean safe = dev.neoplex.core.rules.ZoneService.inSafeZone(p);
        var claim = dev.neoplex.core.opac.Opac.api(p.getServer()).getServerClaimsManager().get(p.serverLevel().dimension().location(), p.blockPosition());
        String place = claim == null ? "Rogue Lands" : dev.neoplex.core.land.LandNames.name(p.getServer(), claim);
        String owner = claim == null ? "" : dev.neoplex.core.land.LandNames.owner(p.getServer(), claim.getPlayerId());
        if (claim == null) {
            var near = dev.neoplex.core.land.Outskirts.owners(p.serverLevel(), p.blockPosition());
            if (!near.isEmpty()) { place = "Outskirts"; owner = ownerWords(p.getServer(), near); }
        }
        return new dev.neoplex.core.net.StatusPayload(safe, place, owner, Economies.fmt(Economies.get().bank(p.getUUID())),
                r.debt > 0 ? Economies.fmt(r.debt) : "", dev.neoplex.core.Config.GRACE_SECONDS.get());
    }

    /** "Alex" or "the government" (and both where they overlap), for "only Alex can build". */
    static String ownerWords(MinecraftServer server, java.util.Set<UUID> os) {
        java.util.List<String> n = new java.util.ArrayList<>();
        for (UUID o : os) n.add(dev.neoplex.core.land.Outskirts.GOVERNMENT.equals(o) ? "the government" : dev.neoplex.core.land.LandNames.owner(server, o));
        return String.join(" and ", n);
    }

    private static void line(ServerPlayer p, String owner, int order, Component text) {
        p.connection.send(new ClientboundSetScorePacket(owner, OBJ, order, Optional.of(text), Optional.of(BlankFormat.INSTANCE)));
    }

    public static void forget(UUID id) {
        LAST.remove(id);
        CHUNK.remove(id);
    }

    private BalanceSidebar() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        LAST.clear();
        CHUNK.clear();
    }
}

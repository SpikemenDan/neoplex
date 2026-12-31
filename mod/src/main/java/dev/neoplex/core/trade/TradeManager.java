package dev.neoplex.core.trade;

import dev.neoplex.core.Config;
import dev.neoplex.core.rules.CombatTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** /trade requests and the open trade sessions. Memory only: a restart cancels everything (items are returned on close). */
public final class TradeManager {
    private record Request(UUID from, long expiresAt) {}

    private static final Map<UUID, Request> REQUESTS = new HashMap<>(); // keyed by the player asked
    private static final Map<UUID, TradeSession> SESSIONS = new HashMap<>();

    public static Component request(ServerPlayer from, ServerPlayer to) {
        String why = cantTrade(from, to);
        if (why != null) return Component.literal(why);
        // If they already asked us, this is an accept.
        Request back = REQUESTS.get(from.getUUID());
        if (back != null && back.from.equals(to.getUUID()) && back.expiresAt > System.currentTimeMillis()) {
            return accept(from, to);
        }
        REQUESTS.put(to.getUUID(), new Request(from.getUUID(), System.currentTimeMillis() + Config.TRADE_REQUEST_SECONDS.get() * 1000L));
        String name = from.getGameProfile().getName();
        to.sendSystemMessage(dev.neoplex.core.Theme.msg(name + " wants to trade. ").withStyle(dev.neoplex.core.Theme.ACCENT)
                .append(Component.literal("[Accept]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/trade accept " + name))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("/trade accept " + name)))))
                .append(Component.literal(" "))
                .append(Component.literal("[Deny]").withStyle(s -> s.withColor(ChatFormatting.RED)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/trade deny " + name)))));
        return Component.literal("Trade request sent to " + to.getGameProfile().getName() + ".");
    }

    /** `me` accepts a request from `from`. */
    public static Component accept(ServerPlayer me, ServerPlayer from) {
        Request r = REQUESTS.get(me.getUUID());
        if (r == null || !r.from.equals(from.getUUID()) || r.expiresAt < System.currentTimeMillis()) {
            return Component.literal("No trade request from " + from.getGameProfile().getName() + ".");
        }
        String why = cantTrade(me, from);
        if (why != null) return Component.literal(why);
        REQUESTS.remove(me.getUUID());
        TradeSession s = new TradeSession(from, me);
        SESSIONS.put(from.getUUID(), s);
        SESSIONS.put(me.getUUID(), s);
        s.open();
        return Component.literal("Trading with " + from.getGameProfile().getName() + ".");
    }

    public static Component deny(ServerPlayer me, ServerPlayer from) {
        Request r = REQUESTS.remove(me.getUUID());
        if (r != null && r.from.equals(from.getUUID())) {
            from.sendSystemMessage(dev.neoplex.core.Theme.msg(me.getGameProfile().getName() + " declined your trade."));
        }
        return Component.literal("Trade declined.");
    }

    private static String cantTrade(ServerPlayer a, ServerPlayer b) {
        if (a == b) return "You can't trade with yourself.";
        if (SESSIONS.containsKey(a.getUUID())) return "You're already trading.";
        if (SESSIONS.containsKey(b.getUUID())) return b.getGameProfile().getName() + " is already trading.";
        if (CombatTracker.isTagged(a.getUUID()) || CombatTracker.isTagged(b.getUUID())) return "You can't trade during a fight.";
        if (a.isSpectator() || b.isSpectator()) return "Spectators can't trade.";
        int max = Config.TRADE_MAX_DISTANCE.get();
        if (max > 0 && (a.level() != b.level() || a.distanceToSqr(b) > (double) max * max)) {
            return "You need to be within " + max + " blocks of " + b.getGameProfile().getName() + " to trade.";
        }
        return null;
    }

    /** Who asked this player to trade, or null. */
    public static UUID askedBy(UUID player) {
        Request r = REQUESTS.get(player);
        return r == null || r.expiresAt < System.currentTimeMillis() ? null : r.from;
    }

    /** Why these two can't trade right now, in a word or two for the menu, or null. */
    public static String unable(ServerPlayer a, ServerPlayer b) {
        if (SESSIONS.containsKey(b.getUUID())) return "Trading";
        if (CombatTracker.isTagged(a.getUUID()) || CombatTracker.isTagged(b.getUUID())) return "In a Fight";
        return cantTrade(a, b) == null ? null : "Too Far Away";
    }

    static void ended(TradeSession s) {
        SESSIONS.values().removeIf(x -> x == s);
    }

    /** Logout, death or a fight: cancel and give items back. */
    public static void cancelFor(UUID player, String reason) {
        TradeSession s = SESSIONS.get(player);
        if (s != null) s.cancel(reason);
    }

    public static boolean isTrading(UUID player) {
        return SESSIONS.containsKey(player);
    }

    private TradeManager() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        REQUESTS.clear();
        SESSIONS.clear();
    }
}

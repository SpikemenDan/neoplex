package dev.neoplex.core;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Quiet messages. Small things go on the line above the hotbar; receipts and alerts also wait in the menu's Notices.
 * Anything important (money taken, bounties, court, status) stays in chat with Theme.msg.
 */
public final class Notify {
    public static final int KEEP = 10;

    private Notify() {}

    /** One short line above the hotbar. */
    public static void bar(ServerPlayer p, String text) {
        if (p != null) p.displayClientMessage(Component.literal(text), true);
    }

    /**
     * Saved in the player's Notices (newest last) with a short note above the hotbar. Players whose game can't show the
     * menu (no Core) get it in chat instead, so nothing is lost.
     */
    public static void notice(MinecraftServer server, UUID id, String text) {
        PlayerRecord r = PPData.get(server).player(id);
        r.notices.add(System.currentTimeMillis() + "|" + text);
        while (r.notices.size() > KEEP) r.notices.remove(0);
        PPData.get(server).setDirty();
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p == null) return;
        if (hasMenu(p)) bar(p, text.length() > 70 ? text.substring(0, 67).trim() + "..." : text);
        else p.sendSystemMessage(Theme.msg(text));
    }

    /** To everyone online, and kept in each one's Notices. */
    public static void noticeAll(MinecraftServer server, String text) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) notice(server, p.getUUID(), text);
    }

    static boolean hasMenu(ServerPlayer p) {
        return p.connection != null && p.connection.hasChannel(dev.neoplex.core.net.MenuPayload.TYPE);
    }
}

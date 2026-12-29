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
 * A notice is stored as "millis|key|count|text" (newest last); notices with the same key merge into one line.
 */
public final class Notify {
    public static final int KEEP = 10;

    private Notify() {}

    /** One short line above the hotbar. */
    public static void bar(ServerPlayer p, String text) {
        if (p != null) p.displayClientMessage(Component.literal(text), true);
    }

    public static void notice(MinecraftServer server, UUID id, String text) {
        notice(server, id, null, text, null);
    }

    /**
     * Saved in the player's Notices with a short note above the hotbar (barText, or the text cut short). Players whose
     * game can't show the menu (no Core) get it in chat instead. A notice with the same key replaces the older one and
     * counts up, so one busy dock can't push everything else out.
     */
    public static void notice(MinecraftServer server, UUID id, String key, String text, String barText) {
        if (key != null) key = key.replace("|", "/");
        PlayerRecord r = PPData.get(server).player(id);
        int count = 1;
        if (key != null) {
            for (int i = r.notices.size() - 1; i >= 0; i--) {
                String[] n = split(r.notices.get(i));
                if (key.equals(n[1])) {
                    count = parse(n[2]) + 1;
                    r.notices.remove(i);
                }
            }
        }
        r.notices.add(System.currentTimeMillis() + "|" + (key == null ? "" : key) + "|" + count + "|" + text);
        while (r.notices.size() > KEEP) r.notices.remove(0);
        PPData.get(server).setDirty();
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p == null) return;
        if (hasMenu(p)) {
            String b = barText != null ? barText : text;
            bar(p, b.length() > 70 ? b.substring(0, 67).trim() + "..." : b);
        } else p.sendSystemMessage(Theme.msg(text));
    }

    /** To every player the server knows, online or not, and kept in each one's Notices. */
    public static void noticeAll(MinecraftServer server, String key, String text) {
        for (UUID id : new java.util.ArrayList<>(PPData.get(server).players.keySet())) notice(server, id, key, text, null);
    }

    /** At login: how many notices arrived since the player last looked at the Status tab. */
    public static void onJoin(ServerPlayer p) {
        PlayerRecord r = PPData.get(p.getServer()).player(p.getUUID());
        int unread = 0;
        for (String s : r.notices) if (parseLong(split(s)[0]) > r.noticesSeen) unread++;
        if (unread == 0 || !hasMenu(p)) return; // without Core they already got each one in chat
        p.sendSystemMessage(Theme.msg(unread + (unread == 1 ? " new notice" : " new notices") + " in the Neoplex menu (J)."));
    }

    /** Fields of a stored notice: at, key, count, text. Also reads the plain "millis|text" form. */
    public static String[] split(String s) {
        String[] f = s.split("\\|", 4);
        if (f.length == 4) return f;
        if (f.length >= 2) return new String[]{f[0], "", "1", s.substring(f[0].length() + 1)};
        return new String[]{"0", "", "1", s};
    }

    public static int parse(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 1; }
    }

    public static long parseLong(String s) {
        try { return Long.parseLong(s); } catch (NumberFormatException e) { return 0; }
    }

    static boolean hasMenu(ServerPlayer p) {
        return p.connection != null && p.connection.hasChannel(dev.neoplex.core.net.MenuPayload.TYPE);
    }
}

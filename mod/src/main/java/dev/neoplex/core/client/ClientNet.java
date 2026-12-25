package dev.neoplex.core.client;

import dev.neoplex.core.net.LegacyPayloads;
import dev.neoplex.core.net.MenuRequestPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends to the server on whichever channel it has, so this game works with older and newer servers. */
final class ClientNet {
    static void requestMenu(int tab, String page) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        if (conn.hasChannel(MenuRequestPayload.TYPE)) PacketDistributor.sendToServer(new MenuRequestPayload(tab, page));
        else if (conn.hasChannel(LegacyPayloads.MenuRequest.TYPE)) PacketDistributor.sendToServer(new LegacyPayloads.MenuRequest(tab));
    }

    private ClientNet() {}
}

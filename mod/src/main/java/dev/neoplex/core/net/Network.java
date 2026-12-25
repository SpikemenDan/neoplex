package dev.neoplex.core.net;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Network {
    private static final java.util.Map<java.util.UUID, Long> LAST_MENU = new java.util.concurrent.ConcurrentHashMap<>();

    public static void register(RegisterPayloadHandlersEvent e) {
        var reg = e.registrar("3").optional();
        reg.playToClient(StatusPayload.TYPE, StatusPayload.CODEC, (payload, ctx) -> ClientStatus.current = payload);
        reg.playToClient(MenuPayload.TYPE, MenuPayload.CODEC, (payload, ctx) -> ClientStatus.menu(payload));
        reg.playToServer(MenuRequestPayload.TYPE, MenuRequestPayload.CODEC, (payload, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer p) || !dev.neoplex.core.Gate.on) return;
            long now = System.currentTimeMillis();
            Long last = LAST_MENU.get(p.getUUID());
            if (last != null && now - last < 150) return; // a held key or a spammed button can't flood the server
            LAST_MENU.put(p.getUUID(), now);
            PacketDistributor.sendToPlayer(p, MenuData.build(p, payload.tab(), payload.page()));
        });
    }

    /** Whether this player's game has Neoplex Core and can show the status display. */
    public static boolean hasDisplay(ServerPlayer p) {
        return p.connection.hasChannel(StatusPayload.TYPE);
    }

    public static void send(ServerPlayer p, StatusPayload s) {
        PacketDistributor.sendToPlayer(p, s);
    }

    private Network() {}
}

package dev.neoplex.core.net;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Network {
    public static void register(RegisterPayloadHandlersEvent e) {
        e.registrar("1").optional().playToClient(StatusPayload.TYPE, StatusPayload.CODEC,
                (payload, ctx) -> ClientStatus.current = payload);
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

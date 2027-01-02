package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Whose Outskirts a player stands in ("Alex's Outskirts", empty for none), for the line under their minimap. */
public record OutskirtsNamePayload(String name) implements CustomPacketPayload {
    public static final Type<OutskirtsNamePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "outskirts_name"));
    public static final StreamCodec<ByteBuf, OutskirtsNamePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, OutskirtsNamePayload::name, OutskirtsNamePayload::new);
    private static final Map<UUID, String> LAST = new ConcurrentHashMap<>();

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** Sends the name when it changed. */
    public static void update(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(TYPE)) return;
        String name = dev.neoplex.core.land.Outskirts.title(p, dev.neoplex.core.land.Outskirts.owners(p.serverLevel(), p.blockPosition()));
        if (name.equals(LAST.getOrDefault(p.getUUID(), ""))) return;
        LAST.put(p.getUUID(), name);
        PacketDistributor.sendToPlayer(p, new OutskirtsNamePayload(name));
    }

    public static void forget(UUID id) { LAST.remove(id); }

    public static void resetForNewWorld() { LAST.clear(); }
}

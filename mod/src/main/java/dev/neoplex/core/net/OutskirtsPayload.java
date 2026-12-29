package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The Outskirts chunks around a player, so their game can draw the light yellow line. Only the server knows them. */
public record OutskirtsPayload(List<Long> chunks) implements CustomPacketPayload {
    public static final Type<OutskirtsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "outskirts"));
    public static final StreamCodec<ByteBuf, OutskirtsPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list(512)), OutskirtsPayload::chunks, OutskirtsPayload::new);
    static final int RADIUS = 6;
    private static final Map<UUID, List<Long>> LAST = new ConcurrentHashMap<>();

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** About once a second: sends the chunks when they changed. */
    public static void update(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(TYPE)) return;
        var level = p.serverLevel();
        int pcx = p.chunkPosition().x, pcz = p.chunkPosition().z;
        List<Long> out = new ArrayList<>();
        for (int dx = -RADIUS; dx <= RADIUS; dx++)
            for (int dz = -RADIUS; dz <= RADIUS; dz++)
                if (!dev.neoplex.core.land.Outskirts.owners(level, pcx + dx, pcz + dz).isEmpty()) out.add(ChunkPos.asLong(pcx + dx, pcz + dz));
        out.add(0, (long) level.dimension().location().hashCode()); // first entry: which world these are for
        if (out.equals(LAST.get(p.getUUID()))) return;
        LAST.put(p.getUUID(), out);
        PacketDistributor.sendToPlayer(p, new OutskirtsPayload(out));
    }

    public static void forget(UUID id) { LAST.remove(id); }
}

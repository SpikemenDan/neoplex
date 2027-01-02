package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Live state for an open player-to-player trade (partner, money offers, accept states, gov value estimates,
 * and status messages), sent beside the 6-row trade chest. Clients with Neoplex Core draw TradeScreen from
 * this and interact with the same container slots; older clients fall back to the vanilla chest.
 */
public record TradePayload(int containerId, CompoundTag data) implements CustomPacketPayload {
    public static final Type<TradePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "trade"));
    public static final StreamCodec<ByteBuf, TradePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TradePayload::containerId, ByteBufCodecs.COMPOUND_TAG, TradePayload::data, TradePayload::new);

    public static boolean wanted(ServerPlayer p) { return p.connection != null && p.connection.hasChannel(TYPE); }

    public static void send(ServerPlayer p, int containerId, CompoundTag data) {
        PacketDistributor.sendToPlayer(p, new TradePayload(containerId, data));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

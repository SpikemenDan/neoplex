package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** What's in the player's purse: how many of each coin, highest first. */
public record PursePayload(List<Long> counts) implements CustomPacketPayload {
    public static final Type<PursePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "purse"));
    public static final StreamCodec<ByteBuf, PursePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list(16)), PursePayload::counts, PursePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void send(ServerPlayer p, long[] counts) {
        if (p.connection == null || !p.connection.hasChannel(TYPE)) return;
        List<Long> l = new java.util.ArrayList<>();
        for (long c : counts) l.add(c);
        PacketDistributor.sendToPlayer(p, new PursePayload(l));
    }

    /** The client asks to take coins out: coin index (highest first) and how many; coin -2 puts the inventory's coins in, count 0 just sends the purse. */
    public record Take(int coin, int count) implements CustomPacketPayload {
        public static final Type<Take> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "purse_take"));
        public static final StreamCodec<ByteBuf, Take> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Take::coin, ByteBufCodecs.VAR_INT, Take::count, Take::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}

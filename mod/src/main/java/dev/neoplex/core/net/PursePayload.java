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

    /**
     * The client asks to move coins:
     * coin >= 0: withdraw up to count of that coin index (highest first).
     * coin == -1: sync only.
     * coin == -2: sweep all loose inventory coins in.
     * coin == -3: deposit coins held on the cursor (count <= 0 for all, else up to count).
     * coin == -4: deposit coins from player inventory menu slot index = count.
     */
    public record Take(int coin, int count) implements CustomPacketPayload {
        public static final Type<Take> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "purse_take"));
        public static final StreamCodec<ByteBuf, Take> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Take::coin, ByteBufCodecs.VAR_INT, Take::count, Take::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}

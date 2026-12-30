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
 * What a counter's or bank's screen shows (names, prices, balances), sent beside the chest it opens. A game with
 * Neoplex Core draws its own screen from this and presses the same chest slots; without it, or on an older version,
 * the chest itself is the screen. The data is a tag so it can grow without a new channel.
 */
public record LecternPayload(int containerId, CompoundTag data) implements CustomPacketPayload {
    public static final Type<LecternPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "lectern"));
    public static final StreamCodec<ByteBuf, LecternPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LecternPayload::containerId, ByteBufCodecs.COMPOUND_TAG, LecternPayload::data, LecternPayload::new);

    public static boolean wanted(ServerPlayer p) { return p.connection != null && p.connection.hasChannel(TYPE); }

    public static void send(ServerPlayer p, int containerId, CompoundTag data) { PacketDistributor.sendToPlayer(p, new LecternPayload(containerId, data)); }

    /** Asks for the All Items tab: "list" (both markets) or "i:<item id>" (one item's numbers and last 7 days). */
    public record Ask(String what) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "lectern_ask"));
        public static final StreamCodec<ByteBuf, Ask> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(256), Ask::what, Ask::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The answer. */
    public record Info(CompoundTag data) implements CustomPacketPayload {
        public static final Type<Info> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "lectern_info"));
        public static final StreamCodec<ByteBuf, Info> CODEC = StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, Info::data, Info::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

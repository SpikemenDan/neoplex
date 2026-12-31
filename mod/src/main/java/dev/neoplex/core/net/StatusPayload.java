package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * What the status display shows, sent by the server whenever it changes. Optional: players
 * without Neoplex Core on their game never get it and keep the sidebar instead. Only one of bank and debt is ever
 * above 0: the game shows them as one number, and games before 0.29 as two.
 */
public record StatusPayload(boolean safe, String place, String owner, String bank, String debt, int grace) implements CustomPacketPayload {
    public static final Type<StatusPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "status2"));
    public static final StreamCodec<ByteBuf, StatusPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StatusPayload::safe,
            ByteBufCodecs.STRING_UTF8, StatusPayload::place,
            ByteBufCodecs.STRING_UTF8, StatusPayload::owner,
            ByteBufCodecs.STRING_UTF8, StatusPayload::bank,
            ByteBufCodecs.STRING_UTF8, StatusPayload::debt,
            ByteBufCodecs.VAR_INT, StatusPayload::grace,
            StatusPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

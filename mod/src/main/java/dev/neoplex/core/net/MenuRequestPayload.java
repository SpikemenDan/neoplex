package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The client asks for the Neoplex menu, opened on the given tab. */
public record MenuRequestPayload(int tab) implements CustomPacketPayload {
    public static final Type<MenuRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "menu_request"));
    public static final StreamCodec<ByteBuf, MenuRequestPayload> CODEC = ByteBufCodecs.VAR_INT.map(MenuRequestPayload::new, MenuRequestPayload::tab);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

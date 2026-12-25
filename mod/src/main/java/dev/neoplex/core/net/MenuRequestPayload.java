package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The client asks for the Neoplex menu, opened on the given tab and page ("" for the tab's first page). */
public record MenuRequestPayload(int tab, String page) implements CustomPacketPayload {
    public static final Type<MenuRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "menu_request2"));
    public static final StreamCodec<ByteBuf, MenuRequestPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MenuRequestPayload::tab, ByteBufCodecs.stringUtf8(2048), MenuRequestPayload::page, MenuRequestPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

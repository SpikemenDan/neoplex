package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * The Neoplex menu's contents, built on the server so it can change without a client update. Each tab is a list of
 * rows; the client only knows how to draw them. Optional, like the status display.
 */
public record MenuPayload(int open, List<Tab> tabs) implements CustomPacketPayload {
    /** HEADING: big title with value at the right; ROW: label and value; BUTTON: runs a command; NOTE: small grey line; SECTION: coral sub-heading. */
    public static final int HEADING = 0, ROW = 1, BUTTON = 2, NOTE = 3, SECTION = 4, ACTION = 5;

    public record Row(int kind, String icon, String label, String value, int color, String command) {
        public static Row heading(String label, String value, int color) { return new Row(HEADING, "", label, value, color, ""); }
        public static Row row(String icon, String label, String value, int color) { return new Row(ROW, icon, label, value, color, ""); }
        public static Row button(String label, String command) { return new Row(BUTTON, "", label, "", 0, command); }
        /** A button in the top-right corner, beside the heading. */
        public static Row action(String label, String command) { return new Row(ACTION, "", label, "", 0, command); }
        public static Row note(String text) { return new Row(NOTE, "", text, "", 0, ""); }
        public static Row section(String text) { return new Row(SECTION, "", text, "", 0, ""); }
    }

    public record Tab(String title, List<Row> rows) {}

    public static final Type<MenuPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "menu"));
    public static final StreamCodec<ByteBuf, MenuPayload> CODEC = StreamCodec.of(MenuPayload::write, MenuPayload::read);

    static void write(ByteBuf raw, MenuPayload m) {
        FriendlyByteBuf b = new FriendlyByteBuf(raw);
        b.writeVarInt(m.open);
        b.writeVarInt(m.tabs.size());
        for (Tab t : m.tabs) {
            b.writeUtf(t.title);
            b.writeVarInt(t.rows.size());
            for (Row r : t.rows) {
                b.writeVarInt(r.kind);
                b.writeUtf(r.icon);
                b.writeUtf(r.label);
                b.writeUtf(r.value);
                b.writeInt(r.color);
                b.writeUtf(r.command);
            }
        }
    }

    static MenuPayload read(ByteBuf raw) {
        FriendlyByteBuf b = new FriendlyByteBuf(raw);
        int open = b.readVarInt();
        int n = Math.min(b.readVarInt(), 16);
        List<Tab> tabs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String title = b.readUtf();
            int rows = Math.min(b.readVarInt(), 200);
            List<Row> list = new ArrayList<>();
            for (int j = 0; j < rows; j++)
                list.add(new Row(b.readVarInt(), b.readUtf(), b.readUtf(), b.readUtf(), b.readInt(), b.readUtf()));
            tabs.add(new Tab(title, list));
        }
        return new MenuPayload(open, tabs);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

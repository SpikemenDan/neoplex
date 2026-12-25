package dev.neoplex.core.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * The status and menu channels exactly as Neoplex Core 0.19 to 0.23 sent them, so a player with an older (or newer)
 * Core can always join: NeoForge refuses a join when both sides know a channel at different versions, even an optional
 * one. These never change. Newer features use the "...2" channels, sent only to games that have them.
 */
public final class LegacyPayloads {
    public record Status(boolean safe, String place, String bank, String debt) implements CustomPacketPayload {
        public static final Type<Status> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "status"));
        public static final StreamCodec<ByteBuf, Status> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Status::safe,
                ByteBufCodecs.STRING_UTF8, Status::place,
                ByteBufCodecs.STRING_UTF8, Status::bank,
                ByteBufCodecs.STRING_UTF8, Status::debt,
                Status::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }

        static Status of(StatusPayload s) { return new Status(s.safe(), s.place(), s.bank(), s.debt()); }

        StatusPayload upgrade() { return new StatusPayload(safe, place, "", bank, debt, 5); }
    }

    public record Menu(int open, List<MenuPayload.Tab> tabs) implements CustomPacketPayload {
        public static final Type<Menu> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "menu"));
        public static final StreamCodec<ByteBuf, Menu> CODEC = StreamCodec.of(Menu::write, Menu::read);

        static void write(ByteBuf raw, Menu m) {
            FriendlyByteBuf b = new FriendlyByteBuf(raw);
            b.writeVarInt(m.open);
            b.writeVarInt(m.tabs.size());
            for (MenuPayload.Tab t : m.tabs) {
                b.writeUtf(t.title());
                b.writeVarInt(t.rows().size());
                for (MenuPayload.Row r : t.rows()) {
                    b.writeVarInt(r.kind());
                    b.writeUtf(r.icon());
                    b.writeUtf(r.label());
                    b.writeUtf(r.value());
                    b.writeInt(r.color());
                    b.writeUtf(r.command());
                }
            }
        }

        static Menu read(ByteBuf raw) {
            FriendlyByteBuf b = new FriendlyByteBuf(raw);
            int open = b.readVarInt();
            int n = Math.min(b.readVarInt(), 16);
            List<MenuPayload.Tab> tabs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                String title = b.readUtf();
                int rows = Math.min(b.readVarInt(), 256);
                List<MenuPayload.Row> list = new ArrayList<>();
                for (int j = 0; j < rows; j++)
                    list.add(new MenuPayload.Row(b.readVarInt(), b.readUtf(), b.readUtf(), b.readUtf(), b.readInt(), b.readUtf()));
                tabs.add(new MenuPayload.Tab(title, list));
            }
            return new Menu(open, tabs);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }

        /** An older game only knows rows 0 to 5 and runs commands as they are: drop maps, pages and text boxes. */
        static Menu of(MenuPayload m) {
            List<MenuPayload.Tab> tabs = new ArrayList<>();
            for (MenuPayload.Tab t : m.tabs()) {
                List<MenuPayload.Row> rows = new ArrayList<>();
                for (MenuPayload.Row r : t.rows()) {
                    String cmd = r.command();
                    if (cmd.startsWith(MenuPayload.CONFIRM)) cmd = cmd.substring(cmd.lastIndexOf('|') + 1);
                    if (cmd.startsWith(MenuPayload.PAGE)) cmd = "";
                    int kind = r.kind();
                    if (kind == MenuPayload.MAP || kind == MenuPayload.SWATCH || kind == MenuPayload.BACK || kind == MenuPayload.INPUT) continue;
                    if (kind == MenuPayload.LINK) kind = cmd.isEmpty() ? MenuPayload.ROW : MenuPayload.BUTTON;
                    if ((kind == MenuPayload.BUTTON || kind == MenuPayload.ACTION) && cmd.isEmpty()) continue;
                    rows.add(new MenuPayload.Row(kind, r.icon(), r.label(), r.value(), r.color(), cmd));
                }
                tabs.add(new MenuPayload.Tab(t.title(), rows));
            }
            return new Menu(m.open(), tabs);
        }

        MenuPayload upgrade() { return new MenuPayload(open, "", tabs); }
    }

    public record MenuRequest(int tab) implements CustomPacketPayload {
        public static final Type<MenuRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "menu_request"));
        public static final StreamCodec<ByteBuf, MenuRequest> CODEC = ByteBufCodecs.VAR_INT.map(MenuRequest::new, MenuRequest::tab);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private LegacyPayloads() {}
}

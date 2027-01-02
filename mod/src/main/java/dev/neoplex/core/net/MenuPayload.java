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
public record MenuPayload(int open, String page, List<Tab> tabs) implements CustomPacketPayload {
    /** HEADING: big title with value at the right; ROW: label and value; BUTTON: runs a command; NOTE: small grey line; SECTION: coral sub-heading. */
    public static final int HEADING = 0, ROW = 1, BUTTON = 2, NOTE = 3, SECTION = 4, ACTION = 5;
    /** MAP: a grid of nearby chunks (value = rows of cell codes joined by '/'); BACK: link to the page above; INPUT: a text box and a Save button (command has {} for the text); LINK: a row that opens a page or runs a command. */
    public static final int MAP = 6, BACK = 7, INPUT = 8, LINK = 9;
    /** SWATCH: colour choices (label = names joined by '|', value = hex colours joined by ',', color = the picked one, command has {} for the name). */
    public static final int SWATCH = 10;
    /** BAR: a stock bar (value = "now/normal"); CHART: a small line chart (value = numbers joined by ',', empty for gaps; color = how many are sold at once). Older games skip both. */
    public static final int BAR = 11, CHART = 12;
    /** VINTAGES: what each Vintage of an item sells for, in one line (value = "0=40,1=44,..."), with a ? on the box's title that says what a Vintage is (label). Older games skip it. */
    public static final int VINTAGES = 13;
    /** A section of the Status tab: the game leaves out the lines it has no room for, since the full log is a click away. */
    public static final String LOG = "Money Log";
    /** SECTION's color when it's half a page wide. */
    public static final int HALF = 1;
    /** A LINK whose icon starts with this is a market's goods, drawn as slots like the inside of a chest: "item=price;item=price;...". A price like "64 for 16 Plex" puts the 64 on the item, like a stack; "5/320" is a stock and its normal amount, written beside the item. Older games draw the link. */
    public static final String SLOTS = "slots:";
    /** An INPUT's color when its box takes a whole amount of Plex: only digits. Older games take any text, and the command refuses what isn't a number. */
    public static final int AMOUNT = 1;
    /** A command starting with this opens another page of the same tab instead of running. */
    public static final String PAGE = "page:";
    /** A command the player's own game handles: switches the border glow on or off (client setting, no packet). */
    public static final String CLIENT_BORDERS = "pp borders"; // older games just send it, and the server explains
    /** "confirm|Title|Body|Button label|command": ask first, run the command only after Confirm. */
    public static final String CONFIRM = "confirm|";
    /** In a button's icon field: a line sets it apart from the button before it. Older games draw no line. */
    public static final String APART = "|";

    private static final java.util.Set<String> SMALL = java.util.Set.of("a", "an", "the", "of", "in", "on", "to", "for", "and", "or", "at", "by", "as", "per");

    /** Title Case for labels, values and buttons (not for notes, which are sentences). */
    public static String tc(String s) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder b = new StringBuilder(s.length());
        boolean first = true;
        for (String word : s.split(" ", -1)) {
            if (b.length() > 0) b.append(' ');
            if (word.isEmpty()) { b.append(word); continue; }
            char c = word.charAt(0);
            boolean small = !first && SMALL.contains(word.toLowerCase(java.util.Locale.ROOT))
                    || !word.equals(word.toLowerCase(java.util.Locale.ROOT)) && Character.isLowerCase(c); // setting keys like protectionJoinDays stay as typed
            b.append(Character.isLowerCase(c) && !small ? Character.toUpperCase(c) + word.substring(1) : word);
            first = false;
        }
        return b.toString();
    }

    public record Row(int kind, String icon, String label, String value, int color, String command) {
        /** The same row with its words in Title Case, as the menu shows them. */
        public Row titled() { return new Row(kind, icon, icon.equals("minecraft:player_head") ? label : tc(label), tc(value), color, command); } // a player's name stays as it is
        public static Row heading(String label, String value, int color) { return new Row(HEADING, "", label, value, color, ""); }
        public static Row row(String icon, String label, String value, int color) { return new Row(ROW, icon, label, value, color, ""); }
        public static Row button(String label, String command) { return new Row(BUTTON, "", label, "", 0, command); }
        /** A button in the top-right corner, beside the heading. */
        public static Row action(String label, String command) { return new Row(ACTION, "", label, "", 0, command); }
        public static Row note(String text) { return new Row(NOTE, "", text, "", 0, ""); }
        public static Row section(String text) { return new Row(SECTION, "", text, "", 0, ""); }
        /** A section half a page wide; two in a row stand side by side (older games stack them). */
        public static Row half(String text) { return new Row(SECTION, "", text, "", HALF, ""); }
        public static Row map(String cells, String legend) { return new Row(MAP, "", legend, cells, 0, ""); }
        public static Row back(String label, String page) { return new Row(BACK, "", label, "", 0, PAGE + page); }
        public static Row input(String label, String current, String command) { return new Row(INPUT, "", label, current, 0, command); }
        /** The same, with its button named (older games show "Save"). */
        public static Row input(String label, String current, String button, String command) { return new Row(INPUT, button, label, current, 0, command); }
        /** An amount of Plex to type, with the button that uses it: {} in the command, and in a question it asks first, is what was typed. */
        public static Row amount(String label, long start, String button, String command) { return new Row(INPUT, button, label, "" + start, AMOUNT, command); }
        public static Row bar(long now, long normal) { return new Row(BAR, "", "", now + "/" + normal, 0, ""); }
        public static Row chart(String values, int bundle) { return new Row(CHART, "", "", values, bundle, ""); }
        public static Row vintages(String about, int[] vintages, long[] pays) {
            StringBuilder b = new StringBuilder();
            for (int k = 0; k < vintages.length; k++) b.append(k > 0 ? "," : "").append(vintages[k]).append('=').append(pays[k]);
            return new Row(VINTAGES, "", about, b.toString(), 0, "");
        }
        public static Row link(String icon, String label, String value, int color, String command) { return new Row(LINK, icon, label, value, color, command); }
        public static String confirm(String title, String body, String button, String command) {
            return CONFIRM + String.join("|", title.replace("|", "/"), body.replace("|", "/"), button.replace("|", "/"), command);
        }
    }

    public record Tab(String title, List<Row> rows) {}

    public static final Type<MenuPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("neoplexcore", "menu2"));
    public static final StreamCodec<ByteBuf, MenuPayload> CODEC = StreamCodec.of(MenuPayload::write, MenuPayload::read);

    static void write(ByteBuf raw, MenuPayload m) {
        FriendlyByteBuf b = new FriendlyByteBuf(raw);
        b.writeVarInt(m.open);
        b.writeUtf(m.page);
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
        String page = b.readUtf(2048);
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
        return new MenuPayload(open, page, tabs);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

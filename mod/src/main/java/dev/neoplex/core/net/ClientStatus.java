package dev.neoplex.core.net;

/** The last status the server sent this game (null when none: another server, or the rules are off). */
public final class ClientStatus {
    public static volatile StatusPayload current;
    public static volatile java.util.List<Long> purse; // coins in the purse, highest first (null until the server says)
    /** The last Neoplex menu the server sent, and a counter that goes up with each one. */
    public static volatile MenuPayload menu;
    /** Whose Outskirts the player stands in, as shown under the minimap ("Alex's Outskirts"); empty for none. */
    public static volatile String outskirts = "";
    public static volatile int menuVersion;
    /** What a counter or bank is about to show, or an update for the open one, until its screen takes it (see LecternPayload). */
    public static volatile LecternPayload lectern;
    /** What a player trade is about to show, or an update for the open one, until TradeScreen takes it (see TradePayload). */
    public static volatile TradePayload trade;
    /** Answers for the All Items tab, picked up by the open screen. */
    public static final java.util.Queue<net.minecraft.nbt.CompoundTag> marketInfo = new java.util.concurrent.ConcurrentLinkedQueue<>();
    /** Active building-plot / storage-area selections rendered in Government Blue (see SelectionRenderer). */
    public static volatile SelectionPayload selection = SelectionPayload.EMPTY;
    /** True while active corner-selection marking is on (so left-click cancels selection instead of breaking blocks). */
    public static volatile boolean selectionMarking;

    static void menu(MenuPayload m) {
        menu = m;
        menuVersion++;
    }

    private ClientStatus() {}
}

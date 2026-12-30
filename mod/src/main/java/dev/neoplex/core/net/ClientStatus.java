package dev.neoplex.core.net;

/** The last status the server sent this game (null when none: another server, or the rules are off). */
public final class ClientStatus {
    public static volatile StatusPayload current;
    public static volatile java.util.List<Long> purse; // coins in the purse, highest first (null until the server says)
    /** The last Neoplex menu the server sent, and a counter that goes up with each one. */
    public static volatile MenuPayload menu;
    /** Outskirts chunks near the player: the first entry is the world's id, the rest chunk positions (null until the server says). */
    public static volatile java.util.List<Long> outskirts;
    public static volatile int menuVersion;
    /** What the open counter or bank shows, and a counter that goes up with each update (see LecternPayload). */
    public static volatile LecternPayload lectern;
    public static volatile int lecternVersion;
    /** Answers for the All Items tab, picked up by the open screen. */
    public static final java.util.Queue<net.minecraft.nbt.CompoundTag> marketInfo = new java.util.concurrent.ConcurrentLinkedQueue<>();

    static void menu(MenuPayload m) {
        menu = m;
        menuVersion++;
    }

    private ClientStatus() {}
}

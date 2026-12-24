package dev.neoplex.core.net;

/** The last status the server sent this game (null when none: another server, or the rules are off). */
public final class ClientStatus {
    public static volatile StatusPayload current;
    private ClientStatus() {}
}

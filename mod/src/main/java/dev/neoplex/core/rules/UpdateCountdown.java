package dev.neoplex.core.rules;

/**
 * Pure-Java state machine for an in-game {@code /update} server restart countdown.
 * Separated from Minecraft classes so it can be unit tested directly on the JUnit classpath.
 */
public final class UpdateCountdown {
    public static final int MAX_SECONDS = 3600;
    public static final int DEFAULT_SECONDS = 60;

    public enum Action { NONE, WARN, EXECUTE }

    public record Tick(Action action, int remaining) {
        public static final Tick NONE = new Tick(Action.NONE, 0);
    }

    private boolean active;
    private int remaining;
    private String by = "";

    public synchronized boolean active() { return active; }
    public synchronized int remaining() { return active ? remaining : 0; }
    public synchronized String scheduledBy() { return active ? by : ""; }

    /** Schedules (or reschedules) a restart in {@code seconds} (clamped to {@code 0..MAX_SECONDS}). */
    public synchronized int schedule(int seconds, String who) {
        int clamped = Math.max(0, Math.min(MAX_SECONDS, seconds));
        this.active = true;
        this.remaining = clamped;
        this.by = who == null ? "" : who;
        return clamped;
    }

    /** Cancels any pending countdown. Returns true if one was active. */
    public synchronized boolean cancel() {
        boolean was = active;
        active = false;
        remaining = 0;
        by = "";
        return was;
    }

    /** Advances the countdown by 1 second. */
    public synchronized Tick tick() {
        if (!active) return Tick.NONE;
        if (remaining <= 0) {
            active = false;
            return new Tick(Action.EXECUTE, 0);
        }
        remaining--;
        if (remaining == 0) {
            active = false;
            return new Tick(Action.EXECUTE, 0);
        }
        if (shouldWarn(remaining)) return new Tick(Action.WARN, remaining);
        return Tick.NONE;
    }

    /** Milestone seconds announced to online players. */
    public static boolean shouldWarn(int seconds) {
        if (seconds <= 0) return false;
        if (seconds <= 5 || seconds == 10 || seconds == 15 || seconds == 30 || seconds == 60) return true;
        return seconds % 60 == 0 && seconds <= 300;
    }

    /** Human-readable span: "1 minute", "2 minutes", "45 seconds", "1 second". */
    public static String formatSeconds(int seconds) {
        if (seconds >= 60 && seconds % 60 == 0) {
            int m = seconds / 60;
            return m == 1 ? "1 minute" : m + " minutes";
        }
        return seconds == 1 ? "1 second" : seconds + " seconds";
    }
}

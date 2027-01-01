package dev.neoplex.core.rules;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Custom Plex currency symbol (U+E9B1, a P with two even vertical legs). Option 2 formatting:
 * price lists and compact rows use the symbol alone; player balances keep the word "Plex" after it.
 * Pure Java so it can be unit tested.
 */
public final class PlexSign {
    public static final String SIGN = "\uE9B1";
    private static final Pattern WORDS = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?|\\{\\}) Plex\\b");
    private static final Pattern SIGNS = Pattern.compile(SIGN + "(\\d[\\d,]*(?:\\.\\d+)?|\\{\\})(?: Plex\\b)?");

    /** Price format: symbol + whole number, minus before both. */
    public static String of(long n) {
        return (n < 0 ? "-" : "") + SIGN + String.format(Locale.ROOT, "%,d", Math.abs(n));
    }

    /** Replaces "N Plex" with "<symbol>N" for compact rows and price lists. Other currency names stay as written. */
    public static String in(String text) {
        return text == null || !text.contains(" Plex") ? text : WORDS.matcher(text).replaceAll(SIGN + "$1");
    }

    /** Keeps "Plex" on player balances: "N Plex" -> "<symbol>N Plex". */
    public static String balance(String text) {
        return text == null || !text.contains(" Plex") ? text : WORDS.matcher(text).replaceAll(SIGN + "$1 Plex");
    }

    /** Converts symbol back to plain words for accessibility/narration. */
    public static String spoken(String text) {
        return text == null || !text.contains(SIGN) ? text : SIGNS.matcher(text).replaceAll("$1 Plex");
    }

    private PlexSign() {}
}

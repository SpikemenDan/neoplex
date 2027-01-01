package dev.neoplex.core.rules;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Custom Plex currency symbol (U+E9B1, a barred P placed tight after the number, e.g. "1,200\uE9B1").
 * Numbers use the symbol alone across HUD, menus, and price lists; the bank lectern book and coin
 * tooltips pair it with "Plex" so players learn the symbol. Pure Java so it can be unit tested.
 */
public final class PlexSign {
    public static final String SIGN = "\uE9B1";
    private static final Pattern WORDS = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?|\\{\\}) Plex\\b");
    private static final Pattern SIGNS = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?|\\{\\})" + SIGN + "(?: \\(Plex\\)| Plex\\b)?");

    /** Price format: whole number + symbol, minus before the number. */
    public static String of(long n) {
        return (n < 0 ? "-" : "") + String.format(Locale.ROOT, "%,d", Math.abs(n)) + SIGN;
    }

    /** Replaces "N Plex" with "N<symbol>" tight for prices, rows, and balances. Other currency names stay as written. */
    public static String in(String text) {
        return text == null || !text.contains(" Plex") ? text : WORDS.matcher(text).replaceAll("$1" + SIGN);
    }

    /** Balance format: compact "N<symbol>" across HUD, purse, and menu rows. */
    public static String balance(String text) {
        return in(text);
    }

    /** Coin tooltip format: "N Plex" -> "N<symbol> (Plex)" so players learn what the symbol means. */
    public static String labeled(String text) {
        return text == null || !text.contains(" Plex") ? text : WORDS.matcher(text).replaceAll("$1" + SIGN + " (Plex)");
    }

    /** Converts symbol back to plain words for accessibility/narration. */
    public static String spoken(String text) {
        return text == null || !text.contains(SIGN) ? text : SIGNS.matcher(text).replaceAll("$1 Plex");
    }

    private PlexSign() {}
}

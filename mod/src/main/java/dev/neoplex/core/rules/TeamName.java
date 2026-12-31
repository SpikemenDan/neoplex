package dev.neoplex.core.rules;

import java.text.Normalizer;
import java.util.Locale;

/** What a team can be called. Players type these, and everyone sees them on the map and in invites. */
public final class TeamName {
    public static final int MAX = 24;
    /** The marks Open Parties and Claims takes in a party's name, beside letters, digits and spaces. */
    private static final String MARKS = "_'\"!?,-&%*():";

    /** Without color codes, and with single spaces. */
    public static String clean(String s) {
        return s.replaceAll("\u00a7.?", "").replaceAll("\\s+", " ").trim();
    }

    /** Why a cleaned name can't be used, or null. */
    public static String problem(String s) {
        if (s.length() > MAX) return "A team's name can have " + MAX + " characters at most.";
        for (char c : s.toCharArray()) // Latin letters only, so no look-alikes from other alphabets
            if (c > 0x17F || !(Character.isLetterOrDigit(c) || c == ' ' || MARKS.indexOf(c) >= 0)) return "A team's name can have letters, numbers, spaces and " + MARKS;
        String plain = plain(s), letters = plain.replace(" ", "");
        if (letters.isEmpty()) return "A team's name needs a letter or a number.";
        if (letters.contains("gover") || letters.equals("gov") || letters.equals("govt") || (" " + plain).matches(".* govt? .*|.* govt?$")) return "That name could be mistaken for the government.";
        return null;
    }

    /** The name everyone sees: what the leader chose, cut to size, or the fallback when it's empty or not allowed. */
    public static String shown(String chosen, String fallback) {
        String s = clean(chosen == null ? "" : chosen);
        if (s.length() > MAX) s = s.substring(0, MAX).trim();
        return s.isEmpty() || problem(s) != null ? fallback : s;
    }

    /** Whether two names read the same: "B0b's Team" and "bobs team". */
    public static boolean same(String a, String b) { return plain(a).replace(" ", "").equals(plain(b).replace(" ", "")); }

    /** Lower case letters and digits, without accents, digits that stand for letters as those letters. */
    private static String plain(String s) {
        String t = Normalizer.normalize(s, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT).replaceAll("\\p{M}", "")
                .replace('0', 'o').replace('\u00f8', 'o').replace('3', 'e').replace('6', 'g').replace('9', 'g').replace("'", "");
        return t.replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private TeamName() {}
}

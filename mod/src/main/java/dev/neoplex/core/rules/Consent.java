package dev.neoplex.core.rules;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;

/** Who still has to say yes, kept free of Minecraft classes so it can be unit-tested. */
public final class Consent {
    /** The owners who haven't agreed, in order; empty means go ahead. Every owner counts. */
    public static <T> Set<T> missing(Collection<T> owners, Predicate<T> agrees) {
        Set<T> out = new LinkedHashSet<>();
        for (T o : owners) if (!agrees.test(o)) out.add(o);
        return out;
    }

    private Consent() {}
}

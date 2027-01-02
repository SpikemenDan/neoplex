package dev.neoplex.core.ambush;

import java.lang.ref.WeakReference;

/**
 * Prevents Create Aeronautics: AMBUSH's {@code AirshipCrewNavigationMixin} from
 * recursively converting the same point in {@code PathNavigation.moveTo(DDDD)Z}
 * into a {@link StackOverflowError} (and prevents double-conversion of already
 * crew-frame {@code rangedApproach} targets).
 */
public final class AmbushNavGuard {
    private static final class Slot {
        WeakReference<Object> mob;
        long xBits;
        long yBits;
        long zBits;
        boolean active;
    }

    private static final ThreadLocal<Slot> LAST_CONVERTED = ThreadLocal.withInitial(Slot::new);

    private AmbushNavGuard() {}

    /** Records a point already converted into crew-frame coordinates for {@code mob}. */
    public static void markCrewFrame(Object mob, double x, double y, double z) {
        if (mob == null) return;
        Slot s = LAST_CONVERTED.get();
        s.mob = new WeakReference<>(mob);
        s.xBits = Double.doubleToLongBits(x);
        s.yBits = Double.doubleToLongBits(y);
        s.zBits = Double.doubleToLongBits(z);
        s.active = true;
    }

    /**
     * Returns {@code true} when {@code pointNeedsConversion} must return {@code false}:
     * either the coordinates are non-finite, or they match the exact crew-frame point
     * just returned by {@code worldPointInCrewFrame} / {@code rangedApproach} for this mob.
     */
    public static boolean shouldSkipConversion(Object mob, double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return true;
        if (mob == null) return false;
        Slot s = LAST_CONVERTED.get();
        if (s.active && s.mob != null && s.mob.get() == mob
                && s.xBits == Double.doubleToLongBits(x)
                && s.yBits == Double.doubleToLongBits(y)
                && s.zBits == Double.doubleToLongBits(z)) {
            s.mob = null;
            s.active = false;
            return true;
        }
        return false;
    }

    /** Clears this thread's guard slot (for tests). */
    public static void clear() {
        Slot s = LAST_CONVERTED.get();
        s.mob = null;
        s.active = false;
    }
}

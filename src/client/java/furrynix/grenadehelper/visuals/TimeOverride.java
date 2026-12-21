package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;

import java.util.Locale;

/** Client-side time of day: maps the override setting onto the day the server is currently in. */
public final class TimeOverride {
    public static final int DAY_TICKS = 24_000;
    public static final int DAWN = 23_500;
    public static final int NOON = 6_000;
    public static final int SUNSET = 12_500;
    public static final int NIGHT = 18_000;

    private TimeOverride() {
    }

    /** Ticks into the day for a mode, or -1 when the server's time applies. */
    public static int ticks(UiSettings.TimeMode mode, Integer customTicks) {
        if (mode == null) {
            return -1;
        }
        return switch (mode) {
            case SERVER -> -1;
            case DAWN -> DAWN;
            case NOON -> NOON;
            case SUNSET -> SUNSET;
            case NIGHT -> NIGHT;
            case CUSTOM -> Math.floorMod(customTicks == null ? NOON : customTicks, DAY_TICKS);
        };
    }

    /** The time of day the client shows. The day count stays the server's, so the moon phase is unchanged. */
    public static long apply(UiSettings.TimeMode mode, Integer customTicks, long serverTime) {
        int ticks = ticks(mode, customTicks);
        if (ticks < 0) {
            return serverTime;
        }
        return serverTime - Math.floorMod(serverTime, (long) DAY_TICKS) + ticks;
    }

    /** 24-hour clock text for a tick of the day (tick 0 is 06:00). */
    public static String clock(int ticks) {
        int t = Math.floorMod(ticks, DAY_TICKS);
        int hours = (t / 1000 + 6) % 24;
        int minutes = t % 1000 * 60 / 1000;
        return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
    }
}

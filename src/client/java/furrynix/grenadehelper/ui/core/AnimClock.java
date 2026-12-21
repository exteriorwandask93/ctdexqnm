package furrynix.grenadehelper.ui.core;

/**
 * Time sources for UI and HUD animation. {@link #now()} is the wall clock (timers, spinners, toast lifetimes).
 * {@link #animTime()} is the animation timeline every {@link Tween} runs on: it advances once per rendered frame by
 * the real frame time clamped to [0, {@value #MAX_DT_MS}] ms, so motion is frame-rate independent and a stalled
 * frame makes animations pause for a moment instead of jumping ahead.
 */
public final class AnimClock {
    public static final float MAX_DT_MS = 100F;
    private static volatile boolean reduceMotion;
    private static long overrideNow = -1L;
    private static long lastTimelineNanos = -1L;
    private static double timelineMs;

    private long lastFrameNanos = -1L;
    private float dtMs;

    public static long now() {
        return overrideNow >= 0 ? overrideNow : System.nanoTime() / 1_000_000L;
    }

    /** Test hook; pass a negative value to restore the real clock. */
    public static void setOverrideNow(long millis) {
        overrideNow = millis;
    }

    /** Advances the shared animation timeline; call at the start of every rendered UI or HUD frame. */
    public static void frame() {
        long nowNanos = System.nanoTime();
        if (lastTimelineNanos >= 0) {
            advance((nowNanos - lastTimelineNanos) / 1_000_000F);
        }
        lastTimelineNanos = nowNanos;
    }

    /** Moves the timeline by one frame of {@code dtMs}, clamped like a real frame. */
    public static void advance(float dtMs) {
        timelineMs += clampDt(dtMs);
    }

    public static float clampDt(float dtMs) {
        return Float.isNaN(dtMs) ? 0F : Math.max(0F, Math.min(MAX_DT_MS, dtMs));
    }

    /** Position on the animation timeline in ms. */
    public static double animTime() {
        return overrideNow >= 0 ? overrideNow : timelineMs;
    }

    public static boolean reduceMotion() {
        return reduceMotion;
    }

    public static void setReduceMotion(boolean value) {
        reduceMotion = value;
    }

    /** Scales a spec duration; reduce-motion collapses it to zero. */
    public static float duration(float ms) {
        return reduceMotion ? 0F : ms;
    }

    /** Advances the frame and returns the clamped delta in ms. */
    public float tick() {
        long nowNanos = System.nanoTime();
        if (lastFrameNanos < 0) {
            dtMs = 0F;
        } else {
            dtMs = clampDt((nowNanos - lastFrameNanos) / 1_000_000F);
        }
        lastFrameNanos = nowNanos;
        return dtMs;
    }

    public float dtMs() {
        return dtMs;
    }

    /** Exponential smoothing factor {@code 1 - e^(-dt/tau)}. */
    public static float smoothing(float dtMs, float tauMs) {
        if (tauMs <= 0F || reduceMotion) {
            return 1F;
        }
        return 1F - (float) Math.exp(-dtMs / tauMs);
    }
}

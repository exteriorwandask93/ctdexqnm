package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.ui.core.AnimClock;

/**
 * Timeline of the animated skies. It advances by the real frame time clamped like every other animation in the mod,
 * so a stalled frame never makes clouds or aurora jump, and its rate eases to zero while "Reduce motion" is on (and
 * back to one when it is switched off), so the sky settles into a still picture instead of freezing mid-step.
 */
public final class SkyClock {
    /** Time constant of the ease between running and frozen. */
    public static final float EASE_TAU_MS = 450F;
    private static final float SETTLE_EPSILON = 0.002F;

    private double timeMs;
    private float rate = 1F;
    private long lastNanos = -1L;

    /** Advances by the wall-clock time since the previous call; the first call only arms the clock. */
    public double frame(boolean reduceMotion, int speedPercent) {
        long now = System.nanoTime();
        float dtMs = lastNanos < 0L ? 0F : (now - lastNanos) / 1_000_000F;
        lastNanos = now;
        return advance(dtMs, reduceMotion, speedPercent);
    }

    public double advance(float dtMs, boolean reduceMotion) {
        return advance(dtMs, reduceMotion, 100);
    }

    /** Scale only the clamped delta: changing speed must not seek the timeline or change the ease duration. */
    public double advance(float dtMs, boolean reduceMotion, int speedPercent) {
        float dt = AnimClock.clampDt(dtMs);
        float target = reduceMotion ? 0F : 1F;
        rate += (target - rate) * (1F - (float) Math.exp(-dt / EASE_TAU_MS));
        if (Math.abs(target - rate) < SETTLE_EPSILON) {
            rate = target;
        }
        timeMs += dt * rate * (Math.clamp(speedPercent, 20, 250) / 100.0);
        return timeMs;
    }

    public double timeMs() {
        return timeMs;
    }

    public float seconds() {
        return (float) (timeMs / 1000.0);
    }

    /** 1 while running, 0 once frozen. */
    public float rate() {
        return rate;
    }
}

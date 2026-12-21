package furrynix.grenadehelper.ui.core;

/**
 * Eased tween toward a target value on the clamped animation timeline ({@link AnimClock#animTime()}); retargeting
 * starts from the current animated value, so interrupted motion never snaps.
 */
public final class Tween {
    private float from;
    private float to;
    private double start;
    private float duration;
    private Easing easing = Easing.OUT_CUBIC;

    public Tween(float initial) {
        this.from = initial;
        this.to = initial;
    }

    public float value() {
        if (duration <= 0F) {
            return to;
        }
        float t = (float) ((AnimClock.animTime() - start) / duration);
        if (t >= 1F) {
            return to;
        }
        return from + (to - from) * easing.clampedApply(t);
    }

    public float target() {
        return to;
    }

    public boolean running() {
        return duration > 0F && AnimClock.animTime() - start < duration;
    }

    /** Animates to {@code target}; ignored when already heading there. */
    public Tween animateTo(float target, float durationMs, Easing curve) {
        if (target == to) {
            return this;
        }
        this.from = value();
        this.to = target;
        this.start = AnimClock.animTime();
        this.duration = AnimClock.duration(durationMs);
        this.easing = curve;
        return this;
    }

    /** Restarts from {@code fromValue} even when the target is unchanged. */
    public Tween restart(float fromValue, float target, float durationMs, Easing curve) {
        this.from = fromValue;
        this.to = target;
        this.start = AnimClock.animTime();
        this.duration = AnimClock.duration(durationMs);
        this.easing = curve;
        return this;
    }

    public Tween snap(float value) {
        this.from = value;
        this.to = value;
        this.duration = 0F;
        return this;
    }

    /** Animates with separate in/out timings, the common hover pattern. */
    public float toggle(boolean on, float inMs, float outMs, Easing curve) {
        animateTo(on ? 1F : 0F, on ? inMs : outMs, curve);
        return value();
    }
}

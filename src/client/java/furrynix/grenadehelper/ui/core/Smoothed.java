package furrynix.grenadehelper.ui.core;

/** Frame-rate independent exponential follower with separate rise and fall time constants. */
public final class Smoothed {
    private final float tauRise;
    private final float tauFall;
    private float value;
    private float target;

    public Smoothed(float initial, float tauRiseMs, float tauFallMs) {
        this.value = initial;
        this.target = initial;
        this.tauRise = tauRiseMs;
        this.tauFall = tauFallMs;
    }

    public float update(float newTarget, float dtMs) {
        this.target = newTarget;
        float tau = newTarget > value ? tauRise : tauFall;
        value += (newTarget - value) * AnimClock.smoothing(dtMs, tau);
        if (Math.abs(newTarget - value) < 0.001F) {
            value = newTarget;
        }
        return value;
    }

    public float value() {
        return value;
    }

    public float target() {
        return target;
    }

    public void snap(float v) {
        value = v;
        target = v;
    }
}

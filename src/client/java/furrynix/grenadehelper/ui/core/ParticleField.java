package furrynix.grenadehelper.ui.core;

import furrynix.grenadehelper.config.UiSettings.ParticleStyle;

/**
 * Simulation behind the menu's floating background particles. All state lives in fixed primitive arrays created once,
 * so updating never allocates: particles are respawned in place. Motion is integrated with the frame's clamped
 * delta time, which makes it frame-rate independent and immune to lag spikes.
 */
public final class ParticleField {
    public static final int CAPACITY = 96;
    /** Reference area (GUI px) the base counts are tuned for; larger windows get more, up to {@link #CAPACITY}. */
    private static final float REFERENCE_AREA = 480F * 270F;
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    final float[] x = new float[CAPACITY];
    final float[] y = new float[CAPACITY];
    final float[] size = new float[CAPACITY];
    /** Rotation in radians (petals, fireflies' heading). */
    final float[] rotation = new float[CAPACITY];
    /** Horizontal squash in [0.25, 1] that makes petals tumble; 1 for everything else. */
    final float[] flip = new float[CAPACITY];
    /** Opacity in [0, 1] for this frame, after fades, flicker and twinkle. */
    final float[] opacity = new float[CAPACITY];
    /** 0 = far and faint, 1 = near; also scales parallax. */
    final float[] depth = new float[CAPACITY];
    /** Position between the two particle colours. */
    final float[] tint = new float[CAPACITY];
    /** Sprite variant: 0 = the style's main sprite, 1 = its accent sprite (star sparkles). */
    final byte[] variant = new byte[CAPACITY];

    private final float[] vx = new float[CAPACITY];
    private final float[] vy = new float[CAPACITY];
    private final float[] baseAlpha = new float[CAPACITY];
    private final float[] ageMs = new float[CAPACITY];
    private final float[] lifeMs = new float[CAPACITY];
    private final float[] phase = new float[CAPACITY];
    private final float[] rate = new float[CAPACITY];
    private final float[] spin = new float[CAPACITY];

    private ParticleStyle style = ParticleStyle.OFF;
    private int count;
    private int width;
    private int height;
    private double timeS;
    private long random = 0x9E3779B97F4A7C15L;

    /** True when a style actually draws something and motion is allowed. */
    public static boolean visible(ParticleStyle style, boolean reduceMotion) {
        return !reduceMotion && style != null && style != ParticleStyle.OFF && style != ParticleStyle.AUTO;
    }

    public ParticleStyle style() {
        return style;
    }

    public int count() {
        return count;
    }

    /** Particles drawn for a style in a window of the given GUI size. */
    public static int countFor(ParticleStyle style, int width, int height) {
        int base = switch (style) {
            case MOTES -> 34;
            case EMBERS -> 40;
            case SNOW -> 56;
            case PETALS -> 24;
            case STARS -> 64;
            case FIREFLIES -> 20;
            default -> 0;
        };
        if (base == 0 || width <= 0 || height <= 0) {
            return 0;
        }
        float scale = (float) Math.sqrt(width * (float) height / REFERENCE_AREA);
        return Math.max(base / 2, Math.min(CAPACITY, Math.round(base * Math.max(0.5F, Math.min(2F, scale)))));
    }

    /**
     * Advances the field by one frame. A new style or window size reseeds the particles already spread over the
     * whole area, so the background never starts empty.
     */
    public void update(ParticleStyle next, int w, int h, float dtMs) {
        if (next == null || next == ParticleStyle.AUTO) {
            next = ParticleStyle.OFF;
        }
        if (next != style || w != width || h != height) {
            style = next;
            width = w;
            height = h;
            count = countFor(next, w, h);
            for (int i = 0; i < count; i++) {
                spawn(i, true);
            }
        }
        if (count == 0) {
            return;
        }
        float dt = AnimClock.clampDt(dtMs) / 1000F;
        timeS += dt;
        float t = (float) (timeS % 3600.0);
        switch (style) {
            case MOTES -> motes(t, dt, dtMs);
            case EMBERS -> embers(t, dt, dtMs);
            case SNOW -> snow(t, dt, dtMs);
            case PETALS -> petals(t, dt, dtMs);
            case STARS -> stars(t, dt);
            case FIREFLIES -> fireflies(t, dt, dtMs);
            default -> {
            }
        }
    }

    private void motes(float t, float dt, float dtMs) {
        for (int i = 0; i < count; i++) {
            ageMs[i] += AnimClock.clampDt(dtMs);
            x[i] += (vx[i] + (float) Math.sin(t * rate[i] + phase[i]) * 3F * depth[i]) * dt;
            y[i] += vy[i] * dt;
            if (ageMs[i] >= lifeMs[i] || outside(i, 12F)) {
                spawn(i, false);
            }
            opacity[i] = baseAlpha[i] * envelope(i, 1500F, 1800F);
        }
    }

    private void embers(float t, float dt, float dtMs) {
        for (int i = 0; i < count; i++) {
            ageMs[i] += AnimClock.clampDt(dtMs);
            x[i] += (vx[i] + (float) Math.sin(t * rate[i] + phase[i]) * 8F) * dt;
            y[i] += vy[i] * dt;
            if (ageMs[i] >= lifeMs[i] || y[i] < -10F) {
                spawn(i, false);
            }
            float flicker = 0.72F + 0.28F * (float) Math.sin(t * rate[i] * 5F + phase[i] * 3F);
            opacity[i] = baseAlpha[i] * flicker * envelope(i, 350F, lifeMs[i] * 0.4F);
        }
    }

    private void snow(float t, float dt, float dtMs) {
        for (int i = 0; i < count; i++) {
            ageMs[i] += AnimClock.clampDt(dtMs);
            x[i] += (vx[i] + (float) Math.sin(t * rate[i] + phase[i]) * 6F) * dt;
            y[i] += vy[i] * dt;
            if (y[i] > height + 8F || x[i] < -16F || x[i] > width + 16F) {
                spawn(i, false);
            }
            opacity[i] = baseAlpha[i] * Math.min(1F, ageMs[i] / 600F);
        }
    }

    private void petals(float t, float dt, float dtMs) {
        for (int i = 0; i < count; i++) {
            ageMs[i] += AnimClock.clampDt(dtMs);
            x[i] += (vx[i] + (float) Math.sin(t * rate[i] + phase[i]) * 10F) * dt;
            y[i] += vy[i] * dt;
            rotation[i] += spin[i] * dt;
            if (rotation[i] > TWO_PI || rotation[i] < -TWO_PI) {
                rotation[i] %= TWO_PI;
            }
            if (y[i] > height + 14F || x[i] > width + 14F) {
                spawn(i, false);
            }
            float tumble = (float) Math.cos(t * rate[i] * 1.7F + phase[i]);
            // Never fully edge-on, so a petal does not blink out mid-fall.
            flip[i] = 0.25F + 0.75F * Math.abs(tumble);
            opacity[i] = baseAlpha[i] * Math.min(1F, ageMs[i] / 700F);
        }
    }

    private void stars(float t, float dt) {
        for (int i = 0; i < count; i++) {
            x[i] -= vx[i] * dt;
            if (x[i] < -8F) {
                x[i] = width + 8F;
                y[i] = nextFloat() * height;
            }
            float twinkle = 0.5F + 0.5F * (float) Math.sin(t * rate[i] + phase[i]);
            opacity[i] = baseAlpha[i] * (0.35F + 0.65F * twinkle * twinkle);
        }
    }

    private void fireflies(float t, float dt, float dtMs) {
        for (int i = 0; i < count; i++) {
            ageMs[i] += AnimClock.clampDt(dtMs);
            rotation[i] += (float) Math.sin(t * 0.6F * rate[i] + phase[i]) * spin[i] * dt;
            x[i] += (float) Math.cos(rotation[i]) * vx[i] * dt;
            y[i] += (float) Math.sin(rotation[i]) * vx[i] * dt;
            // Wrap with a margin so a firefly leaves on one side and drifts back in on the other.
            if (x[i] < -12F) {
                x[i] = width + 12F;
            } else if (x[i] > width + 12F) {
                x[i] = -12F;
            }
            if (y[i] < -12F) {
                y[i] = height + 12F;
            } else if (y[i] > height + 12F) {
                y[i] = -12F;
            }
            float glow = Math.max(0F, (float) Math.sin(t * rate[i] + phase[i]));
            opacity[i] = baseAlpha[i] * (0.12F + 0.88F * glow * glow) * Math.min(1F, ageMs[i] / 900F);
        }
    }

    /** Fade in over {@code inMs} from birth and out over the last {@code outMs} of the particle's life. */
    private float envelope(int i, float inMs, float outMs) {
        float in = Math.min(1F, ageMs[i] / inMs);
        float out = Math.min(1F, Math.max(0F, (lifeMs[i] - ageMs[i]) / outMs));
        return in * out;
    }

    private boolean outside(int i, float margin) {
        return x[i] < -margin || x[i] > width + margin || y[i] < -margin || y[i] > height + margin;
    }

    /** Re-initialises one slot in place. {@code scatter} spreads position and age so a fresh field looks settled. */
    private void spawn(int i, boolean scatter) {
        float d = 0.25F + 0.75F * nextFloat();
        depth[i] = d;
        tint[i] = nextFloat();
        phase[i] = nextFloat() * TWO_PI;
        flip[i] = 1F;
        rotation[i] = 0F;
        spin[i] = 0F;
        variant[i] = 0;
        ageMs[i] = 0F;
        lifeMs[i] = Float.MAX_VALUE;
        x[i] = nextFloat() * width;
        y[i] = nextFloat() * height;
        switch (style) {
            case MOTES -> {
                size[i] = 2.5F + 6.5F * d * d;
                vx[i] = range(-5F, 5F) * d;
                vy[i] = range(-7F, -1F) * d;
                baseAlpha[i] = 0.16F + 0.34F * d;
                rate[i] = range(0.4F, 1.0F);
                lifeMs[i] = range(9000F, 17000F);
                if (scatter) {
                    ageMs[i] = nextFloat() * lifeMs[i];
                }
            }
            case EMBERS -> {
                size[i] = 2.2F + 4.2F * d;
                vx[i] = range(-6F, 6F);
                vy[i] = -(16F + 30F * d);
                baseAlpha[i] = 0.50F + 0.45F * d;
                rate[i] = range(1.2F, 2.8F);
                lifeMs[i] = range(4500F, 9000F);
                if (scatter) {
                    ageMs[i] = nextFloat() * lifeMs[i] * 0.8F;
                } else {
                    y[i] = height + 6F + nextFloat() * 10F;
                }
            }
            case SNOW -> {
                size[i] = 2F + 3.6F * d;
                vx[i] = range(-4F, 4F);
                vy[i] = 10F + 26F * d;
                baseAlpha[i] = 0.30F + 0.50F * d;
                rate[i] = range(0.5F, 1.3F);
                if (scatter) {
                    ageMs[i] = 600F;
                } else {
                    y[i] = -6F - nextFloat() * 10F;
                }
            }
            case PETALS -> {
                size[i] = 5F + 4.5F * d;
                vx[i] = 6F + 12F * nextFloat();
                vy[i] = 14F + 16F * d;
                baseAlpha[i] = 0.32F + 0.36F * d;
                rate[i] = range(0.8F, 1.8F);
                rotation[i] = nextFloat() * TWO_PI;
                spin[i] = range(-1.4F, 1.4F);
                if (scatter) {
                    ageMs[i] = 700F;
                } else if (nextFloat() < 0.75F) {
                    y[i] = -10F - nextFloat() * 12F;
                } else {
                    x[i] = -10F - nextFloat() * 12F;
                    y[i] = nextFloat() * height * 0.7F;
                }
            }
            case STARS -> {
                boolean sparkle = nextFloat() < 0.14F;
                variant[i] = (byte) (sparkle ? 1 : 0);
                size[i] = sparkle ? range(6F, 9.5F) : 1.6F + 2.2F * d;
                vx[i] = 0.5F + 1.4F * d;
                baseAlpha[i] = sparkle ? range(0.6F, 0.95F) : 0.35F + 0.6F * d;
                rate[i] = range(0.6F, 2.2F);
            }
            case FIREFLIES -> {
                size[i] = 4.5F + 4F * d;
                vx[i] = 6F + 9F * nextFloat();
                baseAlpha[i] = 0.55F + 0.4F * d;
                rate[i] = range(0.5F, 1.2F);
                rotation[i] = nextFloat() * TWO_PI;
                spin[i] = range(0.6F, 1.5F);
                if (scatter) {
                    ageMs[i] = 900F;
                }
            }
            default -> {
                size[i] = 0F;
                baseAlpha[i] = 0F;
            }
        }
        opacity[i] = 0F;
    }

    private float range(float min, float max) {
        return min + (max - min) * nextFloat();
    }

    /** xorshift64*: deterministic, allocation-free and good enough for scatter. */
    private float nextFloat() {
        long v = random;
        v ^= v >>> 12;
        v ^= v << 25;
        v ^= v >>> 27;
        random = v;
        return ((v * 0x2545F4914F6CDD1DL) >>> 40) / (float) (1 << 24);
    }
}

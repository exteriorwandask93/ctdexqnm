package furrynix.grenadehelper.ui.core;

/** Easing curves from the motion spec (§2.4). */
public enum Easing {
    LINEAR {
        @Override
        public float apply(float t) {
            return t;
        }
    },
    OUT_QUAD {
        @Override
        public float apply(float t) {
            return 1F - (1F - t) * (1F - t);
        }
    },
    OUT_CUBIC {
        @Override
        public float apply(float t) {
            float u = 1F - t;
            return 1F - u * u * u;
        }
    },
    IN_CUBIC {
        @Override
        public float apply(float t) {
            return t * t * t;
        }
    },
    IN_OUT_CUBIC {
        @Override
        public float apply(float t) {
            if (t < 0.5F) {
                return 4F * t * t * t;
            }
            float u = -2F * t + 2F;
            return 1F - u * u * u / 2F;
        }
    },
    OUT_QUINT {
        @Override
        public float apply(float t) {
            float u = 1F - t;
            return 1F - u * u * u * u * u;
        }
    },
    OUT_EXPO {
        @Override
        public float apply(float t) {
            return t >= 1F ? 1F : 1F - (float) Math.pow(2.0, -10.0 * t);
        }
    },
    /** Damped spring settle: fast start, one soft overshoot of about 6%. */
    SPRING {
        @Override
        public float apply(float t) {
            if (t <= 0F || t >= 1F) {
                return t <= 0F ? 0F : 1F;
            }
            return 1F - (float) (Math.exp(-6.5 * t) * Math.cos(7.5 * t)) * (1F - t);
        }
    },
    /** easeOutBack with overshoot 1.4. */
    OUT_BACK {
        @Override
        public float apply(float t) {
            float c1 = 1.4F;
            float c3 = c1 + 1F;
            float u = t - 1F;
            return 1F + c3 * u * u * u + c1 * u * u;
        }
    };

    public abstract float apply(float t);

    public float clampedApply(float t) {
        return apply(Math.max(0F, Math.min(1F, t)));
    }
}

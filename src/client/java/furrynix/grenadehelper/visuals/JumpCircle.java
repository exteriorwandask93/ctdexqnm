package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.Easing;

/** One reusable takeoff marker, in absolute world coordinates. */
final class JumpCircle {
    double x, y, z;
    float radius, alpha;
    private double startMs;
    private boolean active;

    void start(double x, double y, double z, double nowMs) {
        this.x = x;
        this.y = y + 0.015;
        this.z = z;
        startMs = nowMs;
        active = true;
    }

    void clear() {
        active = false;
        alpha = 0F;
    }

    boolean update(UiSettings.Jump settings, double nowMs, boolean reduceMotion) {
        if (!active || !settings.enabled || nowMs >= startMs + settings.duration) {
            clear();
            return false;
        }
        float t = (float) Math.max(0, (nowMs - startMs) / settings.duration);
        float expansion = reduceMotion ? 1F : Easing.OUT_CUBIC.apply(t);
        radius = settings.radius * 0.01F * expansion;
        alpha = 1F - t * t;
        return radius > 0F;
    }
}

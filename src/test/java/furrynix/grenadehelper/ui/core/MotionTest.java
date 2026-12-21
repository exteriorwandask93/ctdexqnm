package furrynix.grenadehelper.ui.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless checks of the animation timeline: frame-rate independence, lag-spike clamping and reduced motion. */
class MotionTest {
    @BeforeEach
    void realClock() {
        AnimClock.setOverrideNow(-1L);
        AnimClock.setReduceMotion(false);
    }

    @AfterEach
    void restore() {
        AnimClock.setOverrideNow(-1L);
        AnimClock.setReduceMotion(false);
    }

    private static void frames(int count, float dtMs) {
        for (int i = 0; i < count; i++) {
            AnimClock.advance(dtMs);
        }
    }

    @Test
    void frameDeltasAreClamped() {
        assertEquals(16F, AnimClock.clampDt(16F));
        assertEquals(AnimClock.MAX_DT_MS, AnimClock.clampDt(5_000F));
        assertEquals(0F, AnimClock.clampDt(-40F), "a clock that steps back never rewinds animations");
        assertEquals(0F, AnimClock.clampDt(Float.NaN));

        double before = AnimClock.animTime();
        AnimClock.advance(12_000F);
        assertEquals(AnimClock.MAX_DT_MS, AnimClock.animTime() - before, 1e-6);
    }

    @Test
    void tweenProgressDependsOnElapsedTimeNotFrameRate() {
        Tween slow = new Tween(0F).animateTo(1F, 200F, Easing.OUT_CUBIC);
        frames(4, 25F);
        float at30ish = slow.value();

        Tween fast = new Tween(0F).animateTo(1F, 200F, Easing.OUT_CUBIC);
        frames(25, 4F);
        float at250 = fast.value();

        assertEquals(at30ish, at250, 1e-4, "100 ms of animation looks the same at 40 and 250 fps");
        assertEquals(Easing.OUT_CUBIC.apply(0.5F), at250, 1e-4);
    }

    @Test
    void stalledFrameDoesNotSkipTheAnimation() {
        Tween tween = new Tween(0F).animateTo(1F, 400F, Easing.LINEAR);
        frames(4, 10F);
        assertEquals(0.1F, tween.value(), 1e-4);

        AnimClock.advance(3_000F);
        assertEquals(0.1F + AnimClock.MAX_DT_MS / 400F, tween.value(), 1e-4, "a 3 s hitch advances by one clamped frame");
        assertTrue(tween.running());

        frames(40, 10F);
        assertEquals(1F, tween.value());
        assertFalse(tween.running());
    }

    @Test
    void retargetingContinuesFromTheCurrentValue() {
        Tween tween = new Tween(0F).animateTo(1F, 200F, Easing.LINEAR);
        frames(10, 10F);
        float mid = tween.value();
        assertEquals(0.5F, mid, 1e-4);

        tween.animateTo(0F, 200F, Easing.LINEAR);
        assertEquals(mid, tween.value(), 1e-4, "no snap when the direction reverses");
        frames(10, 10F);
        assertEquals(0.25F, tween.value(), 1e-4);
    }

    @Test
    void reducedMotionSnapsEveryTransition() {
        AnimClock.setReduceMotion(true);

        Tween tween = new Tween(0F).animateTo(1F, 240F, Easing.SPRING);
        assertEquals(1F, tween.value(), "no intermediate frame");
        assertFalse(tween.running());
        assertEquals(1F, new Tween(0F).toggle(true, 120F, 160F, Easing.OUT_QUAD));
        assertEquals(1F, new Tween(0F).restart(0F, 1F, 280F, Easing.LINEAR).value(), "tab and menu transitions");
        assertEquals(0F, AnimClock.duration(220F));
        assertEquals(1F, AnimClock.smoothing(16F, 60F), "exponential followers jump to their target");

        Smoothed scroll = new Smoothed(0F, 60F, 60F);
        assertEquals(120F, scroll.update(120F, 16F));
    }

    @Test
    void smoothingIsFrameRateIndependent() {
        Smoothed coarse = new Smoothed(0F, 60F, 60F);
        Smoothed fine = new Smoothed(0F, 60F, 60F);
        for (int i = 0; i < 4; i++) {
            coarse.update(100F, 25F);
        }
        for (int i = 0; i < 20; i++) {
            fine.update(100F, 5F);
        }
        assertEquals(coarse.value(), fine.value(), 0.01F);
    }

    @Test
    void easingCurvesStartAtZeroEndAtOneAndStayBounded() {
        for (Easing easing : Easing.values()) {
            assertEquals(0F, easing.apply(0F), 1e-4, easing.name());
            assertEquals(1F, easing.apply(1F), 1e-3, easing.name());
            assertEquals(0F, easing.clampedApply(-3F), 1e-4, easing.name());
            assertEquals(1F, easing.clampedApply(7F), 1e-3, easing.name());
            for (int i = 0; i <= 100; i++) {
                float value = easing.apply(i / 100F);
                assertTrue(value > -0.05F && value < 1.2F, easing.name() + " at " + i + "%: " + value);
            }
        }
        float peak = 0F;
        for (int i = 0; i <= 100; i++) {
            peak = Math.max(peak, Easing.SPRING.apply(i / 100F));
        }
        assertTrue(peak > 1.02F && peak < 1.08F, "the spring overshoots once, softly: " + peak);
    }
}

package furrynix.grenadehelper.visuals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class MotionBlurTest {
    @ParameterizedTest
    @ValueSource(ints = {60, 80, 144, 240})
    void accumulatedHistoryDecaysAtTheSameRate(int fps) {
        for (int strength : new int[]{5, 45, 100}) {
            double history = MotionBlur.weight(strength, 1.0 / fps);
            assertEquals(MotionBlur.weight(strength, 1.0 / 60), Math.pow(history, fps / 60.0), 1e-6);
        }
    }

    @Test
    void strongerSettingsRetainMoreHistoryButNeverFreeze() {
        assertEquals(0, MotionBlur.weight(0, 1.0 / 60));
        assertEquals(0, MotionBlur.weight(90, Double.NaN));
        assertEquals(0, MotionBlur.weight(90, -1));
        assertTrue(MotionBlur.weight(5, 0.01) < MotionBlur.weight(45, 0.01));
        assertTrue(MotionBlur.weight(45, 0.01) < MotionBlur.weight(100, 0.01));
        assertTrue(MotionBlur.weight(500, 1e-8) < 1);
        assertTrue(MotionBlur.weight(100, 0.1) < MotionBlur.weight(100, 0.01));
    }

    @Test
    void firstFrameResizeToggleScreenSkippedFrameAndWorldChangeSeedNewHistory() {
        var frames = new MotionBlur.History();
        var world = new Object();
        frames.begin(true, world);
        assertEquals(0, frames.next(800, 600, 1, 45));
        frames.begin(true, world);
        assertTrue(frames.next(800, 600, 16_000_001, 45) > 0);
        frames.begin(true, world);
        assertEquals(0, frames.next(1024, 600, 32_000_001, 45));
        frames.begin(true, world);
        assertEquals(0, frames.next(1024, 768, 48_000_001, 45));
        frames.begin(false, world);
        frames.begin(true, world);
        assertEquals(0, frames.next(1024, 768, 64_000_001, 45));
        frames.begin(true, world);
        frames.begin(true, world);
        assertEquals(0, frames.next(1024, 768, 96_000_001, 45));
        frames.begin(true, new Object());
        assertEquals(0, frames.next(1024, 768, 112_000_001, 45));
        frames.begin(false, null);
        frames.begin(true, world);
        assertEquals(0, frames.next(1024, 768, 128_000_001, 45));
        frames.begin(true, world);
        assertEquals(0, frames.next(1024, 768, 1_000_000_000, 45));
    }
}

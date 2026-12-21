package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.AnimClock;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sky animation timing (clamped frames, reduce-motion freeze) and the client-side time-of-day mapping. */
class SkyTimingTest {
    @Test
    void animationIsFrameRateIndependent() {
        SkyClock sixty = new SkyClock();
        SkyClock oneFortyFour = new SkyClock();
        for (int i = 0; i < 600; i++) {
            sixty.advance(1000F / 60F, false);
        }
        for (int i = 0; i < 1440; i++) {
            oneFortyFour.advance(1000F / 144F, false);
        }
        assertEquals(10_000.0, sixty.timeMs(), 5.0);
        assertEquals(sixty.timeMs(), oneFortyFour.timeMs(), 5.0, "the sky moves equally fast at any frame rate");
        assertEquals(sixty.timeMs() / 1000.0, sixty.seconds(), 1e-3);
    }

    @Test
    void speedChangesOnlyFutureMotionAndNeverSeeksAFrozenSky() {
        SkyClock clock = new SkyClock();
        assertEquals(20.0, clock.advance(100F, false, 20), 1e-6);
        assertEquals(270.0, clock.advance(100F, false, 250), 1e-6);
        assertEquals(370.0, clock.advance(100F, false, 100), 1e-6);
        for (int i = 0; i < 60; i++) {
            clock.advance(100F, true, 250);
        }
        double frozen = clock.timeMs();
        assertEquals(frozen, clock.advance(100F, true, 20), 0.0);
        assertEquals(frozen, clock.advance(100F, true, 250), 0.0);
        double firstStep = clock.advance(100F, false, 20) - frozen;
        assertTrue(firstStep > 0.0 && firstStep < 20.0, "resumes gently at the selected speed");
    }

    @Test
    void stalledFramesAreClampedInsteadOfJumping() {
        SkyClock clock = new SkyClock();
        clock.advance(5_000F, false);
        assertEquals(AnimClock.MAX_DT_MS, clock.timeMs(), 1e-3, "a lag spike advances by one clamped frame");
        double before = clock.timeMs();
        clock.advance(-50F, false);
        clock.advance(Float.NaN, false);
        assertEquals(before, clock.timeMs(), 0.0, "bad frame times never move the sky backwards or to NaN");
    }

    @Test
    void reduceMotionEasesTheSkyToAStandstillAndBack() {
        SkyClock clock = new SkyClock();
        for (int i = 0; i < 60; i++) {
            clock.advance(16.6F, false);
        }
        assertEquals(1F, clock.rate(), 0F);

        double previous = clock.timeMs();
        float previousStep = Float.MAX_VALUE;
        for (int i = 0; i < 30; i++) {
            double now = clock.advance(16.6F, true);
            float step = (float) (now - previous);
            assertTrue(step >= 0F && step <= previousStep + 1e-4F, "motion slows down smoothly, with no jump");
            previousStep = step;
            previous = now;
        }
        assertTrue(clock.rate() > 0F && clock.rate() < 1F, "still easing after half a second");
        for (int i = 0; i < 400; i++) {
            clock.advance(16.6F, true);
        }
        assertEquals(0F, clock.rate(), 0F, "fully frozen");
        double frozen = clock.timeMs();
        for (int i = 0; i < 600; i++) {
            clock.advance(16.6F, true);
        }
        assertEquals(frozen, clock.timeMs(), 0.0, "a frozen sky does not drift");

        for (int i = 0; i < 400; i++) {
            clock.advance(16.6F, false);
        }
        assertEquals(1F, clock.rate(), 0F, "motion resumes when the setting is switched off");
        assertTrue(clock.timeMs() > frozen + 5_000.0);
    }

    @Test
    void timeModesMapToTicksOfTheDay() {
        assertEquals(-1, TimeOverride.ticks(UiSettings.TimeMode.SERVER, 3000));
        assertEquals(-1, TimeOverride.ticks(null, 3000));
        assertEquals(TimeOverride.NOON, TimeOverride.ticks(UiSettings.TimeMode.NOON, 0));
        assertEquals(TimeOverride.NIGHT, TimeOverride.ticks(UiSettings.TimeMode.NIGHT, 0));
        assertEquals(13_250, TimeOverride.ticks(UiSettings.TimeMode.CUSTOM, 13_250));
        assertEquals(TimeOverride.NOON, TimeOverride.ticks(UiSettings.TimeMode.CUSTOM, null));
        assertEquals(23_999, TimeOverride.ticks(UiSettings.TimeMode.CUSTOM, -1), "out-of-range values wrap into the day");
        int last = -1;
        for (UiSettings.TimeMode mode : new UiSettings.TimeMode[] {UiSettings.TimeMode.NOON, UiSettings.TimeMode.SUNSET,
                UiSettings.TimeMode.NIGHT, UiSettings.TimeMode.DAWN}) {
            int ticks = TimeOverride.ticks(mode, 0);
            assertTrue(ticks > last && ticks < TimeOverride.DAY_TICKS, "presets follow the day in order");
            last = ticks;
        }
    }

    @Test
    void theOverrideKeepsTheServersDayAndNeverTouchesServerTime() {
        long serverTime = 24_000L * 37 + 9_123;
        assertEquals(serverTime, TimeOverride.apply(UiSettings.TimeMode.SERVER, 6000, serverTime), "server mode is a pass-through");
        long night = TimeOverride.apply(UiSettings.TimeMode.NIGHT, 6000, serverTime);
        assertEquals(24_000L * 37 + TimeOverride.NIGHT, night);
        assertEquals(serverTime / 24_000L, night / 24_000L, "same day, so the moon phase is unchanged");
        assertEquals(24_000L * 37 + 250, TimeOverride.apply(UiSettings.TimeMode.CUSTOM, 250, serverTime));
        long negative = TimeOverride.apply(UiSettings.TimeMode.NOON, 0, -5L);
        assertEquals(TimeOverride.NOON, Math.floorMod(negative, 24_000L));
    }

    @Test
    void clockLabelsUseMinecraftsSixOClockSunrise() {
        assertEquals("06:00", TimeOverride.clock(0));
        assertEquals("12:00", TimeOverride.clock(6_000));
        assertEquals("18:30", TimeOverride.clock(12_500));
        assertEquals("00:00", TimeOverride.clock(18_000));
        assertEquals("05:45", TimeOverride.clock(23_750));
        assertEquals("06:00", TimeOverride.clock(24_000));
    }

    @Test
    void everyCustomSkyHasAStyleAndAShaderBranch() throws Exception {
        assertNull(SkyStyle.of(UiSettings.SkyPreset.SERVER), "the server sky is not drawn by the mod");
        assertNull(SkyStyle.of(null));
        String shader;
        try (InputStream stream = SkyTimingTest.class.getResourceAsStream("/assets/furrynixclient/shaders/core/custom_sky.fsh")) {
            assertNotNull(stream, "the sky shader ships with the mod");
            shader = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        Set<Integer> ids = new HashSet<>();
        int custom = 0;
        for (UiSettings.SkyPreset preset : UiSettings.SkyPreset.values()) {
            if (preset == UiSettings.SkyPreset.SERVER) {
                continue;
            }
            custom++;
            SkyStyle style = SkyStyle.of(preset);
            assertNotNull(style, preset + " has a style");
            assertEquals(preset, style.preset());
            assertTrue(ids.add(style.shaderId()), "shader ids are unique");
            assertTrue(style.shaderId() >= 1 && style.shaderId() <= SkyStyle.values().length);
            assertTrue(shader.contains("sky == " + style.shaderId() + ")"), "shader branch for " + preset);
            assertTrue(style.horizonRed() >= 0F && style.horizonRed() <= 1F);
            assertEquals((style.horizonRgb() >> 8 & 0xFF) / 255F, style.horizonGreen(), 1e-6F);
            assertEquals((style.horizonRgb() & 0xFF) / 255F, style.horizonBlue(), 1e-6F);
        }
        assertEquals(20, custom, "eighteen animations, an image and a solid color");
        assertEquals(SkyStyle.values().length, custom);
        assertTrue(shader.contains("FogColor") && shader.contains("Horizon"), "the sky blends into fog at the horizon");
    }
}

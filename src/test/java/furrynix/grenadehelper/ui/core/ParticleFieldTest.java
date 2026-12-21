package furrynix.grenadehelper.ui.core;

import furrynix.grenadehelper.config.UiSettings.ParticleStyle;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless simulation of every particle preset: bounded, finite, allocation-free and paused by reduced motion. */
class ParticleFieldTest {
    private static final Set<ParticleStyle> DRAWN = EnumSet.of(ParticleStyle.MOTES, ParticleStyle.EMBERS, ParticleStyle.SNOW,
            ParticleStyle.PETALS, ParticleStyle.STARS, ParticleStyle.FIREFLIES);
    private static final int W = 480;
    private static final int H = 270;

    @Test
    void everySelectableStyleIsCoveredHere() {
        Set<ParticleStyle> all = EnumSet.allOf(ParticleStyle.class);
        all.remove(ParticleStyle.AUTO);
        all.remove(ParticleStyle.OFF);
        assertEquals(DRAWN, all);
    }

    @Test
    void particlesStayFiniteVisibleAndNearTheWindowForMinutes() {
        for (ParticleStyle style : DRAWN) {
            ParticleField field = new ParticleField();
            field.update(style, W, H, 16F);
            int count = field.count();
            assertTrue(count >= 10 && count <= ParticleField.CAPACITY, style + " count " + count);

            float brightest = 0F;
            int onScreen = 0;
            // Three minutes at 60 fps.
            for (int frame = 0; frame < 60 * 180; frame++) {
                field.update(style, W, H, 16.6F);
                if (frame % 600 != 599) {
                    continue;
                }
                for (int i = 0; i < count; i++) {
                    assertTrue(Float.isFinite(field.x[i]) && Float.isFinite(field.y[i]), style + " position");
                    assertTrue(field.x[i] > -40F && field.x[i] < W + 40F, style + " x " + field.x[i]);
                    assertTrue(field.y[i] > -40F && field.y[i] < H + 40F, style + " y " + field.y[i]);
                    assertTrue(field.opacity[i] >= 0F && field.opacity[i] <= 1F, style + " opacity " + field.opacity[i]);
                    assertTrue(field.size[i] > 0.5F && field.size[i] < 12F, style + " size " + field.size[i]);
                    assertTrue(field.flip[i] >= 0.25F && field.flip[i] <= 1F, style + " flip " + field.flip[i]);
                    brightest = Math.max(brightest, field.opacity[i]);
                    if (field.x[i] >= 0F && field.x[i] <= W && field.y[i] >= 0F && field.y[i] <= H) {
                        onScreen++;
                    }
                }
            }
            assertTrue(brightest > 0.2F, style + " is actually visible");
            assertTrue(onScreen > count * 18 * 0.6F, style + " keeps the window populated: " + onScreen);
        }
    }

    @Test
    void updatingReusesTheSameArrays() {
        ParticleField field = new ParticleField();
        float[] x = field.x;
        float[] y = field.y;
        float[] opacity = field.opacity;
        float[] size = field.size;
        byte[] variant = field.variant;
        for (ParticleStyle style : DRAWN) {
            for (int frame = 0; frame < 2_000; frame++) {
                field.update(style, W + frame % 3, H, 16F);
            }
        }
        field.update(ParticleStyle.OFF, W, H, 16F);
        assertSame(x, field.x);
        assertSame(y, field.y);
        assertSame(opacity, field.opacity);
        assertSame(size, field.size);
        assertSame(variant, field.variant);
        assertEquals(ParticleField.CAPACITY, field.x.length, "fixed capacity, never grown");
    }

    @Test
    void countScalesWithTheWindowButNeverExceedsCapacity() {
        for (ParticleStyle style : DRAWN) {
            int small = ParticleField.countFor(style, 320, 180);
            int normal = ParticleField.countFor(style, 480, 270);
            int huge = ParticleField.countFor(style, 3840, 2160);
            assertTrue(small > 0 && small <= normal && normal <= huge, style.name());
            assertTrue(huge <= ParticleField.CAPACITY, style.name());
        }
        assertEquals(0, ParticleField.countFor(ParticleStyle.OFF, 480, 270));
        assertEquals(0, ParticleField.countFor(ParticleStyle.MOTES, 0, 0));
    }

    @Test
    void offAndUnresolvedStylesDrawNothing() {
        ParticleField field = new ParticleField();
        field.update(ParticleStyle.STARS, W, H, 16F);
        assertTrue(field.count() > 0);

        field.update(ParticleStyle.OFF, W, H, 16F);
        assertEquals(0, field.count());
        field.update(null, W, H, 16F);
        assertEquals(0, field.count());
        field.update(ParticleStyle.AUTO, W, H, 16F);
        assertEquals(0, field.count(), "AUTO must be resolved by the theme before it reaches the field");
    }

    @Test
    void reducedMotionHidesEveryStyle() {
        for (ParticleStyle style : ParticleStyle.values()) {
            assertFalse(ParticleField.visible(style, true), style.name());
        }
        for (ParticleStyle style : DRAWN) {
            assertTrue(ParticleField.visible(style, false), style.name());
        }
        assertFalse(ParticleField.visible(ParticleStyle.OFF, false));
        assertFalse(ParticleField.visible(ParticleStyle.AUTO, false));
        assertFalse(ParticleField.visible(null, false));
    }

    @Test
    void aLagSpikeMovesParticlesByOneClampedFrame() {
        for (ParticleStyle style : DRAWN) {
            ParticleField spiked = new ParticleField();
            ParticleField clamped = new ParticleField();
            spiked.update(style, W, H, 16F);
            clamped.update(style, W, H, 16F);

            spiked.update(style, W, H, 8_000F);
            clamped.update(style, W, H, AnimClock.MAX_DT_MS);
            for (int i = 0; i < spiked.count(); i++) {
                assertEquals(clamped.x[i], spiked.x[i], 1e-3, style + " x");
                assertEquals(clamped.y[i], spiked.y[i], 1e-3, style + " y");
            }
        }
    }

    @Test
    void motionIsFrameRateIndependent() {
        // Snow falls at a constant speed, so one second must cover the same distance at 30 and at 240 fps.
        ParticleField coarse = new ParticleField();
        ParticleField fine = new ParticleField();
        coarse.update(ParticleStyle.SNOW, W, 100_000, 0F);
        fine.update(ParticleStyle.SNOW, W, 100_000, 0F);
        float startCoarse = coarse.y[0];
        float startFine = fine.y[0];
        for (int i = 0; i < 30; i++) {
            coarse.update(ParticleStyle.SNOW, W, 100_000, 1000F / 30F);
        }
        for (int i = 0; i < 240; i++) {
            fine.update(ParticleStyle.SNOW, W, 100_000, 1000F / 240F);
        }
        float fallCoarse = coarse.y[0] - startCoarse;
        float fallFine = fine.y[0] - startFine;
        assertTrue(fallCoarse > 5F, "snow falls: " + fallCoarse);
        assertEquals(fallCoarse, fallFine, 0.5F);
    }

    @Test
    void aNewStyleOrWindowSizeStartsSpreadOverTheWholeArea() {
        ParticleField field = new ParticleField();
        field.update(ParticleStyle.EMBERS, W, H, 16F);
        int top = 0;
        int bottom = 0;
        for (int i = 0; i < field.count(); i++) {
            if (field.y[i] < H / 2F) {
                top++;
            } else {
                bottom++;
            }
        }
        assertTrue(top > 3 && bottom > 3, "embers do not all start at the bottom edge: " + top + "/" + bottom);

        field.update(ParticleStyle.EMBERS, W * 2, H * 2, 16F);
        boolean usesNewArea = false;
        for (int i = 0; i < field.count(); i++) {
            usesNewArea |= field.x[i] > W || field.y[i] > H;
        }
        assertTrue(usesNewArea, "resizing reseeds into the larger window");
    }
}

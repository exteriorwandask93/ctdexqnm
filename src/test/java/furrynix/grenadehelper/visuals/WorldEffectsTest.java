package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldEffectsTest {
    @Test
    void jumpUsesTakeoffPointCubicExpansionAndFiniteLifetime() {
        UiSettings.Jump jump = new UiSettings.Jump();
        jump.enabled = true;
        jump.duration = 800;
        jump.radius = 200;
        JumpCircle ring = new JumpCircle();
        ring.start(2.25, 64, -92, 1500);
        assertFalse(ring.update(jump, 1500, false));
        assertTrue(ring.update(jump, 1900, false));
        assertEquals(2.25, ring.x);
        assertEquals(64.015, ring.y, 1e-8);
        assertEquals(-92, ring.z);
        assertEquals(1.75F, ring.radius, 1e-6F);
        assertEquals(0.75F, ring.alpha);
        assertTrue(ring.update(jump, 2299, false));
        assertTrue(ring.alpha < 0.01F);
        assertFalse(ring.update(jump, 2300, false));
        assertEquals(0F, ring.alpha, "expired rings must not reappear in a shared particle batch");
    }

    @Test
    void reduceMotionRemovesExpansionAndDisablingDropsLiveRings() {
        JumpCircle ring = new JumpCircle();
        UiSettings.Jump jump = new UiSettings.Jump();
        jump.enabled = true;
        ring.start(0, 0, 0, 0);
        assertTrue(ring.update(jump, 1, true));
        assertEquals(jump.radius * 0.01F, ring.radius);
        jump.enabled = false;
        assertFalse(ring.update(jump, 2, true));
        jump.enabled = true;
        assertFalse(ring.update(jump, 3, true));
        assertEquals(0F, ring.alpha);
    }

    @Test
    void particlesRecycleInRangeAfterTeleportAndCountChanges() {
        UiSettings.Particles settings = new UiSettings.Particles();
        settings.enabled = true;
        settings.count = 250;
        WorldParticles particles = new WorldParticles();
        particles.update(settings, 0, 64, 0, 0, false);
        assertEquals(250, particles.count);
        WorldParticles.Particle last = particles.slots[249];
        particles.update(settings, 15_000_000, 64, -100, 0.05F, false);
        for (WorldParticles.Particle p : particles.slots) {
            double d = Math.hypot(Math.hypot(p.x - 15_000_000, p.z + 100), p.y - 64);
            assertTrue(d >= 2 && d <= 20);
            assertTrue(p.shape >= 0 && p.shape < UiSettings.Shape.MIX.ordinal());
            assertEquals(0F, p.alpha);
        }
        settings.count = 20;
        particles.update(settings, 15_000_000, 64, -100, 0.05F, false);
        assertEquals(20, particles.count);
        settings.enabled = false;
        particles.update(settings, 0, 64, 0, 0.05F, false);
        assertEquals(0, particles.count);
        settings.enabled = true;
        settings.count = 250;
        particles.update(settings, 0, 64, 0, 0.05F, false);
        assertSame(last, particles.slots[249]);
        assertEquals(0F, last.age);
    }

    @Test
    void driftRespondsToSpeedDirectionAndReduceMotion() {
        UiSettings.Particles settings = new UiSettings.Particles();
        settings.enabled = true;
        settings.drift = UiSettings.Drift.RISE;
        WorldParticles particles = new WorldParticles();
        particles.update(settings, 0, 0, 0, 0, false);
        WorldParticles.Particle p = particles.slots[0];
        double original = p.y;
        particles.update(settings, 0, 0, 0, 0.05F, false);
        double step = p.y - original;
        assertTrue(step > 0);
        settings.speed = 200;
        settings.drift = UiSettings.Drift.FALL;
        particles.update(settings, 0, 0, 0, 0.05F, false);
        assertEquals(original - step, p.y, 1e-6);
        double still = p.y;
        particles.update(settings, 0, 0, 0, 0.05F, true);
        assertEquals(still, p.y);
        assertTrue(p.alpha > 0F, "reduce motion must not trap sprites at zero birth opacity");
    }

    @Test
    void fadeCoversBirthExpiryAndBothDistanceBounds() {
        assertEquals(0F, WorldParticles.fade(0, 5, 9));
        assertEquals(0.5F, WorldParticles.fade(0.35F, 5, 9), 1e-6F);
        assertEquals(1F, WorldParticles.fade(2, 5, 9));
        assertEquals(0F, WorldParticles.fade(5, 5, 9));
        assertEquals(0F, WorldParticles.fade(2, 5, 2));
        assertEquals(0.5F, WorldParticles.fade(2, 5, 18), 1e-6F);
        assertEquals(0F, WorldParticles.fade(2, 5, 20));
    }

    @Test
    void atlasHasTransparentMarginsAndGlowingCoresForAllNineSprites() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/assets/furrynixclient/textures/visuals/world_effects.png")) {
            assertNotNull(stream);
            BufferedImage atlas = ImageIO.read(stream);
            assertEquals(1024, atlas.getWidth());
            assertEquals(1024, atlas.getHeight());
            for (int i = 0; i < 3; i++) {
                assertSprite(atlas.getSubimage(i % 2 * 512, i / 2 * 512, 512, 512));
            }
            for (int i = 0; i < UiSettings.Shape.MIX.ordinal(); i++) {
                assertSprite(atlas.getSubimage(512 + i % 4 * 128, 512 + i / 4 * 128, 128, 128));
            }
        }
    }

    private static void assertSprite(BufferedImage sprite) {
        boolean core = false, halo = false;
        int size = sprite.getWidth();
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                int alpha = sprite.getRGB(x, y) >>> 24;
                core |= alpha > 240;
                halo |= alpha > 20 && alpha < 90;
                if (x == 0 || x == size - 1 || y == 0 || y == size - 1) {
                    assertEquals(0, alpha);
                }
            }
        }
        assertTrue(core && halo);
    }
}

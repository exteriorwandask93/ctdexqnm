package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** World grading maths: tone that only darkens above a readable floor, and saturation that stays inside the gamut. */
class GradeMathTest {
    private static final float[] LEVELS = {0F, 0.1F, 0.35F, 0.7F, 1F};
    private static final float[][] COLOURS = {
            {0.80F, 0.42F, 0.16F}, // orange terracotta in sunlight
            {0.36F, 0.60F, 0.22F}, // grass
            {0.55F, 0.72F, 1.00F}, // clear sky, blue already at the gamut edge
            {0.50F, 0.50F, 0.50F}, // stone grey
            {0.07F, 0.05F, 0.04F}, // deep shadow
            {1.00F, 1.00F, 1.00F},
            {0.00F, 0.00F, 0.00F},
            {1.00F, 0.05F, 0.05F}, // already saturated red
    };

    @Test
    void neutralSettingsChangeNothing() {
        assertTrue(GradeMath.neutral(0F, 0F, 100));
        assertFalse(GradeMath.neutral(0.05F, 0F, 100));
        assertFalse(GradeMath.neutral(0F, 0.05F, 100));
        assertFalse(GradeMath.neutral(0F, 0F, 105));
        assertFalse(GradeMath.neutral(0F, 0F, 95));
        for (int i = 0; i <= 100; i++) {
            assertEquals(i / 100F, GradeMath.tone(i / 100F, 0F, 0F), 1e-6F);
        }
        for (float[] colour : COLOURS) {
            assertArrayEquals(colour, GradeMath.grade(colour.clone(), 0F, 0F, 100), 1e-5F);
        }
    }

    @Test
    void toneOnlyDarkensKeepsHighlightsAndNeverCrushesShadows() {
        for (float contrast : LEVELS) {
            for (float shadow : LEVELS) {
                assertEquals(0F, GradeMath.tone(0F, contrast, shadow), 0F);
                assertEquals(1F, GradeMath.tone(1F, contrast, shadow), 1e-6F, "white stays white");
                float previous = 0F;
                for (int i = 1; i <= 255; i++) {
                    float v = i / 255F;
                    float out = GradeMath.tone(v, contrast, shadow);
                    assertTrue(out <= v + 1e-6F, "never brighter than the game drew it");
                    assertTrue(out >= v * GradeMath.MIN_RATIO - 1e-6F, "dark pixels keep a readable share of their light");
                    assertTrue(out >= previous - 1e-6F, "a brighter pixel never ends up darker");
                    previous = out;
                }
            }
        }
        assertEquals(0F, GradeMath.tone(Float.NaN, 0.5F, 0.5F), 0F, "broken input is treated as darkness, not light");
        assertEquals(GradeMath.tone(0.4F, 1F, 1F), GradeMath.tone(0.4F, 9F, 9F), 0F, "strengths are clamped");
    }

    @Test
    void contrastAndShadowDepthAreVisibleOnSunlitTerrain() {
        // The typical luminance of daylit ground, where the 0.1.6 lightmap grade changed nothing at all.
        float ground = 0.35F;
        assertTrue(GradeMath.tone(ground, 0.3F, 0F) < ground * 0.9F, "the default contrast already shows");
        assertTrue(GradeMath.tone(ground, 1F, 0F) < ground * 0.65F, "full contrast is unmistakable");
        assertTrue(GradeMath.tone(ground, 0F, 1F) < ground * 0.85F, "shadow depth reaches mid-dark tones");
        float sky = 0.75F;
        assertTrue(GradeMath.tone(sky, 1F, 0F) > sky * 0.88F, "contrast leaves highlights nearly alone");
        assertEquals(sky, GradeMath.tone(sky, 0F, 1F), 1e-6F, "shadow depth leaves tones above the knee alone");
        float lowLoss = 1F - GradeMath.tone(0.2F, 0.6F, 0.6F) / 0.2F;
        float highLoss = 1F - GradeMath.tone(0.9F, 0.6F, 0.6F) / 0.9F;
        assertTrue(lowLoss > highLoss * 4F, "shadows deepen far more than highlights");
    }

    @Test
    void saturationBoostsColourWithoutLeavingTheGamutOrFlippingHues() {
        for (float[] colour : COLOURS) {
            float before = spread(colour);
            int brightest = argMax(colour);
            int darkest = argMin(colour);
            float previous = before;
            for (int percent = 110; percent <= 200; percent += 10) {
                float[] out = GradeMath.grade(colour.clone(), 0F, 0F, percent);
                for (float channel : out) {
                    assertTrue(channel >= 0F && channel <= 1F, "stays inside the gamut");
                }
                float after = spread(out);
                assertTrue(after >= previous - 1e-4F, "more saturation never means less colour");
                previous = after;
                if (before > 0.01F) {
                    assertEquals(brightest, argMax(out), "the dominant channel stays dominant");
                    assertEquals(darkest, argMin(out), "the weakest channel stays weakest");
                }
            }
        }
        float[] orange = GradeMath.grade(COLOURS[0].clone(), 0F, 0F, 170);
        assertTrue(spread(orange) > spread(COLOURS[0]) * 1.25F, "170 % makes sunlit terrain clearly more vivid");
        assertEquals(GradeMath.luma(COLOURS[0][0], COLOURS[0][1], COLOURS[0][2]), GradeMath.luma(orange[0], orange[1], orange[2]),
                0.03F, "a boost inside the gamut keeps brightness");
        float[] sky = GradeMath.grade(COLOURS[2].clone(), 0F, 0F, 200);
        assertTrue(spread(sky) > spread(COLOURS[2]) * 1.2F, "colours at the gamut edge still deepen");
        assertEquals(1F, sky[2], 1e-5F, "without clipping: the brightest channel does not move");
    }

    @Test
    void desaturationEndsInGreyOfTheSameLuminance() {
        for (float[] colour : COLOURS) {
            float luma = GradeMath.luma(colour[0], colour[1], colour[2]);
            float[] grey = GradeMath.grade(colour.clone(), 0F, 0F, 0);
            assertArrayEquals(new float[] {luma, luma, luma}, grey, 1e-5F);
            float[] half = GradeMath.grade(colour.clone(), 0F, 0F, 50);
            assertEquals(spread(colour) * 0.5F, spread(half), 1e-4F);
        }
        assertEquals(0F, GradeMath.saturation(-40), 0F);
        assertEquals(2F, GradeMath.saturation(900), 0F, "the slider range is clamped");
    }

    @Test
    void theShaderEvaluatesTheSameFormulas() throws Exception {
        String shader;
        try (InputStream stream = GradeMathTest.class.getResourceAsStream("/assets/furrynixclient/shaders/core/world_grade.fsh")) {
            assertNotNull(stream, "world_grade.fsh is packaged");
            shader = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(shader.contains("vec3(0.2126, 0.7152, 0.0722)"), "same luma weights");
        assertTrue(shader.contains("pow(luma, 1.0 + Tone.x * (1.0 - luma))"), "same contrast curve");
        assertTrue(shader.contains("1.0 - Tone.y * (1.0 - smoothstep(0.0, Tone.z, shaped))"), "same shadow toe");
        assertTrue(shader.contains("max(shaped, luma * Tone.w)"), "same readability floor");
        assertTrue(shader.contains("uniform GhGrade") && shader.contains("uniform sampler2D InSampler"),
                "the names WorldGradePass binds");
        assertEquals(0.2126F + 0.7152F + 0.0722F, GradeMath.LUMA_R + GradeMath.LUMA_G + GradeMath.LUMA_B, 1e-6F);
        assertEquals(0F, GradeMath.contrastPower(0F), 0F);
        assertEquals(GradeMath.CONTRAST_POWER, GradeMath.contrastPower(1F), 1e-6F);
        assertEquals(GradeMath.SHADOW_STRENGTH, GradeMath.shadowStrength(1F), 1e-6F);
        assertEquals(1F, GradeMath.softGain(1F, 3F), 0F);
        assertTrue(GradeMath.softGain(5F, 2F) < 2F && GradeMath.softGain(5F, 2F) > 1.9F, "approaches the limit, never crosses it");
        assertEquals(1.05F, GradeMath.softGain(1.05F, 40F), 0.002F, "small boosts pass through");
    }

    @Test
    void presetsAreDistinctReachableAndRoundTrip() {
        UiSettings.Lighting lighting = new UiSettings.Lighting();
        assertEquals(UiSettings.LightingPreset.DEFAULT, LightingPresets.match(lighting), "fresh settings are the Default preset");
        UiSettings.LightingPreset[] curated = {UiSettings.LightingPreset.DEFAULT, UiSettings.LightingPreset.VIBRANT,
                UiSettings.LightingPreset.TACTICAL, UiSettings.LightingPreset.MOODY_DUSK, UiSettings.LightingPreset.DEEP_SHADOW};
        for (UiSettings.LightingPreset preset : curated) {
            LightingPresets.apply(lighting, preset);
            assertEquals(preset, lighting.preset);
            assertEquals(preset, LightingPresets.match(lighting));
            LightingPresets.Look look = LightingPresets.look(preset);
            assertTrue(look.saturation() >= 0 && look.saturation() <= 200 && look.saturation() % 5 == 0, "reachable with the slider");
            assertTrue(look.contrast() >= 0 && look.contrast() <= 100 && look.contrast() % 5 == 0);
            assertTrue(look.shadowDepth() >= 0 && look.shadowDepth() <= 100 && look.shadowDepth() % 5 == 0);
            assertTrue(look.modelShading() >= 0 && look.modelShading() <= 100 && look.modelShading() % 5 == 0);
            assertTrue(look.tintStrength() >= 0F && look.tintStrength() <= 0.5F, "tint stays subtle");
        }
        assertEquals(100, LightingPresets.look(UiSettings.LightingPreset.DEFAULT).saturation());
        assertTrue(LightingPresets.look(UiSettings.LightingPreset.VIBRANT).saturation() >= 150, "Vibrant is the vivid look");
        assertTrue(LightingPresets.look(UiSettings.LightingPreset.DEEP_SHADOW).shadowDepth()
                > LightingPresets.look(UiSettings.LightingPreset.TACTICAL).shadowDepth());
        assertTrue(LightingPresets.look(UiSettings.LightingPreset.TACTICAL).contrast()
                > LightingPresets.look(UiSettings.LightingPreset.DEFAULT).contrast());
        lighting.saturation = 140;
        assertEquals(UiSettings.LightingPreset.CUSTOM, LightingPresets.match(lighting), "edited sliders are a custom look");
    }

    private static float spread(float[] rgb) {
        return Math.max(rgb[0], Math.max(rgb[1], rgb[2])) - Math.min(rgb[0], Math.min(rgb[1], rgb[2]));
    }

    private static int argMax(float[] rgb) {
        return rgb[0] >= rgb[1] && rgb[0] >= rgb[2] ? 0 : rgb[1] >= rgb[2] ? 1 : 2;
    }

    private static int argMin(float[] rgb) {
        return rgb[0] <= rgb[1] && rgb[0] <= rgb[2] ? 0 : rgb[1] <= rgb[2] ? 1 : 2;
    }
}

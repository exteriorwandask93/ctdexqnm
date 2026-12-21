package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Weapon and model shading: a bounded, darkening-only change of the light coordinate. */
class LightingMathTest {
    private static final float[] LEVELS = {0F, 0.1F, 0.35F, 0.7F, 1F};

    @Test
    void modelShadingEasesOffAtNight() {
        assertEquals(1F, LightingMath.daylightScale(1F), 1e-6F, "full shading by day");
        assertEquals(LightingMath.NIGHT_SHADING, LightingMath.daylightScale(0.24F), 1e-6F, "night keeps models readable");
        assertEquals(LightingMath.NIGHT_SHADING, LightingMath.daylightScale(Float.NaN), 1e-6F);
        float previous = 0F;
        for (int i = 0; i <= 20; i++) {
            float scale = LightingMath.daylightScale(i / 20F);
            assertTrue(scale >= previous && scale >= LightingMath.NIGHT_SHADING && scale <= 1F);
            previous = scale;
        }
        int daylight = pack(0, 240);
        int byDay = LightingMath.shadeLight(daylight, LightingMath.daylightScale(1F));
        int byNight = LightingMath.shadeLight(daylight, LightingMath.daylightScale(0.24F));
        assertTrue(byNight >>> 16 > byDay >>> 16, "the same slider removes less light at night");
    }

    private static int pack(int block16, int sky16) {
        return block16 | sky16 << 16;
    }

    @Test
    void modelShadingDarkensBothChannelsButNeverBelowTheFloor() {
        int daylight = pack(0, 240);
        assertEquals(daylight, LightingMath.shadeLight(daylight, 0F), "zero strength is vanilla");
        int shaded = LightingMath.shadeLight(daylight, 1F);
        assertEquals(Math.round(240 * (1F - LightingMath.MODEL_DARKEN)), shaded >>> 16);
        assertEquals(0, shaded & 0xFFFF);
        assertTrue(LightingMath.shadeLight(daylight, 0.5F) >>> 16 > shaded >>> 16, "strength scales the effect");
        // The default 30 % already takes daylight from level 15 to below 13: a visible step, where 0.1.6 moved it
        // by barely one level.
        assertTrue(LightingMath.shadeLight(daylight, 0.3F) >>> 16 <= 13 * 16);
        int mixed = LightingMath.shadeLight(pack(160, 236), 1F);
        assertEquals(Math.round(160 * (1F - LightingMath.MODEL_DARKEN)), mixed & 0xFFFF);
        assertEquals(Math.round(236 * (1F - LightingMath.MODEL_DARKEN)), mixed >>> 16);
        for (float strength : LEVELS) {
            for (int block = 0; block <= 240; block += 8) {
                for (int sky = 0; sky <= 240; sky += 8) {
                    int in = pack(block, sky);
                    int out = LightingMath.shadeLight(in, strength);
                    int outBlock = out & 0xFFFF;
                    int outSky = out >>> 16;
                    assertTrue(outBlock <= block && outSky <= sky, "never brighter than vanilla");
                    int peak = Math.max(block, sky);
                    assertTrue(Math.max(outBlock, outSky) >= Math.min(peak, LightingMath.MODEL_FLOOR),
                            "the brighter channel stays at the readability floor");
                }
            }
        }
    }

    @Test
    void dimModelsAndFullBrightPartsAreLeftAlone() {
        int dim = pack(40, 96);
        assertEquals(dim, LightingMath.shadeLight(dim, 1F), "at or below the floor vanilla brightness is kept exactly");
        assertEquals(0, LightingMath.shadeLight(0, 1F));
        assertEquals(LightingMath.FULL_BRIGHT, LightingMath.shadeLight(LightingMath.FULL_BRIGHT, 1F),
                "emissive parts and GUI previews are not shaded");
        assertEquals(0xF000F0, LightingMath.FULL_BRIGHT);
        assertNotEquals(pack(240, 239), LightingMath.shadeLight(pack(240, 239), 1F));
    }

    @Test
    void tintsOnlyRemoveLight() {
        float[] out = new float[3];
        assertArrayEquals(new float[] {1F, 0.5F, 0.25F}, LightingMath.normalizedTint(0x804020, out), 0.01F);
        assertArrayEquals(new float[] {1F, 1F, 1F}, LightingMath.normalizedTint(0x000000, out), 0F);
        for (SkyStyle style : SkyStyle.values()) {
            LightingMath.normalizedTint(style.ambientRgb(), out);
            assertEquals(1F, Math.max(out[0], Math.max(out[1], out[2])), 1e-6F);
            for (float channel : out) {
                assertTrue(channel > 0.5F && channel <= 1F, style + " keeps a subtle tint");
            }
        }
        for (UiSettings.LightingPreset preset : UiSettings.LightingPreset.values()) {
            LightingPresets.Look look = LightingPresets.look(preset);
            LightingMath.normalizedTint(look.tintRgb(), out);
            // Worst case a tint removes this share of the darkest channel, on top of the tone floor.
            float worst = look.tintStrength() * (1F - Math.min(out[0], Math.min(out[1], out[2])));
            assertTrue(worst < 0.15F, preset + " tint cannot crush shadows");
        }
    }
}

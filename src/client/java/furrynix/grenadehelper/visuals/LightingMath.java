package furrynix.grenadehelper.visuals;

/**
 * Light-coordinate maths of the weapon and model shading hooks. It only ever darkens: nothing comes out brighter than
 * vanilla, and a floor keeps models readable; what vanilla already shows darker than the floor is left untouched.
 */
public final class LightingMath {
    /** Share of the light level removed from models at full shading. */
    public static final float MODEL_DARKEN = 0.5F;
    /** Model shading never pushes the brighter light channel below level 7 (in 1/16 light levels). */
    public static final int MODEL_FLOOR = 7 * 16;
    /** Share of the model shading that is still applied in the dark of night. */
    public static final float NIGHT_SHADING = 0.3F;
    /** Sky 15 + block 15: used for emissive parts and GUI previews, which are never shaded. */
    public static final int FULL_BRIGHT = 0xF000F0;

    private LightingMath() {
    }

    /**
     * How much of the model shading applies for the world's current sky light factor (about 1 by day, 0.24 at night):
     * full by day, easing to {@link #NIGHT_SHADING} in the dark, where models are hard enough to see already.
     */
    public static float daylightScale(float skyLightFactor) {
        float daylight = clamp01((skyLightFactor - 0.3F) / 0.6F);
        return NIGHT_SHADING + (1F - NIGHT_SHADING) * daylight;
    }

    /**
     * Darkens a packed lightmap coordinate (block in the low 16 bits, sky in the high 16, both 0..240) for held items
     * and living models. Both channels scale together; the brighter one stops at {@link #MODEL_FLOOR} unless vanilla
     * is already darker, and the result is never brighter than the input.
     */
    public static int shadeLight(int packed, float strength) {
        float s = clamp01(strength);
        if (s <= 0F || packed == FULL_BRIGHT) {
            return packed;
        }
        int block = packed & 0xFFFF;
        int sky = packed >>> 16 & 0xFFFF;
        int peak = Math.max(block, sky);
        if (peak <= 0) {
            return packed;
        }
        float target = Math.max(peak * (1F - MODEL_DARKEN * s), Math.min(peak, MODEL_FLOOR));
        float scale = Math.min(1F, target / peak);
        return Math.round(block * scale) | Math.round(sky * scale) << 16;
    }

    /** Scales a colour so its largest channel is 1: a tint multiplier that can only remove light. */
    public static float[] normalizedTint(int rgb, float[] out) {
        float r = (rgb >> 16 & 0xFF) / 255F;
        float g = (rgb >> 8 & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b));
        if (max <= 0F) {
            out[0] = out[1] = out[2] = 1F;
        } else {
            out[0] = r / max;
            out[1] = g / max;
            out[2] = b / max;
        }
        return out;
    }

    public static float clamp01(float value) {
        return Float.isNaN(value) ? 0F : Math.max(0F, Math.min(1F, value));
    }
}

package furrynix.grenadehelper.visuals;

/**
 * Colour-grading maths of the world pass. {@code world_grade.fsh} evaluates the same functions from the coefficients
 * computed here, so this class documents and tests what the GPU does.
 * <p>
 * Tone works on perceptual luminance and only ever darkens: contrast sinks dark and mid tones while highlights stay,
 * a toe deepens the shadows, and nothing drops below {@link #MIN_RATIO} of its original luminance, so dark models
 * stay readable. Nothing ends up brighter than the game drew it, so the pass cannot be used to see in the dark.
 * Saturation scales the chroma around that luminance; the gain is limited smoothly to what the gamut allows, so
 * highlights do not clip and hues do not shift.
 */
public final class GradeMath {
    /** Rec. 709 luma weights. */
    public static final float LUMA_R = 0.2126F;
    public static final float LUMA_G = 0.7152F;
    public static final float LUMA_B = 0.0722F;
    /** Exponent added to the darkest tones at full contrast; it fades to nothing toward white. */
    public static final float CONTRAST_POWER = 0.9F;
    /** Share of luminance removed from the deepest shadows at full shadow depth. */
    public static final float SHADOW_STRENGTH = 0.7F;
    /** Luminance below which the shadow toe deepens. */
    public static final float SHADOW_KNEE = 0.6F;
    /** A pixel keeps at least this share of its original luminance. */
    public static final float MIN_RATIO = 0.45F;
    /** Extra saturation given to muted colours, so a boost lifts dull tones before it overdrives vivid ones. */
    public static final float VIBRANCE = 0.5F;
    /** Share of a boost the gamut refused that is applied around the brightest channel instead. */
    public static final float EDGE_CARRY = 0.4F;
    public static final int SATURATION_NEUTRAL = 100;
    public static final int SATURATION_MAX = 200;

    private GradeMath() {
    }

    public static float contrastPower(float contrast) {
        return CONTRAST_POWER * LightingMath.clamp01(contrast);
    }

    public static float shadowStrength(float shadowDepth) {
        return SHADOW_STRENGTH * LightingMath.clamp01(shadowDepth);
    }

    /** Saturation slider (0-200 %) as the shader's multiplier. */
    public static float saturation(int percent) {
        return Math.max(0, Math.min(SATURATION_MAX, percent)) / 100F;
    }

    /** True when the three grading controls leave every pixel untouched, so the pass can be skipped. */
    public static boolean neutral(float contrast, float shadowDepth, int saturationPercent) {
        return contrast <= 0F && shadowDepth <= 0F && saturationPercent == SATURATION_NEUTRAL;
    }

    /**
     * Graded luminance: monotonic, 0 stays 0, 1 stays 1, never above the input and never below
     * {@link #MIN_RATIO} of it.
     */
    public static float tone(float luma, float contrast, float shadowDepth) {
        float v = LightingMath.clamp01(luma);
        if (v <= 0.0001F || v >= 0.9999F) {
            return v;
        }
        float shaped = (float) Math.pow(v, 1F + contrastPower(contrast) * (1F - v));
        shaped *= 1F - shadowStrength(shadowDepth) * (1F - smoothstep(SHADOW_KNEE, shaped));
        return Math.max(shaped, v * MIN_RATIO);
    }

    /**
     * Grades one colour in place (components 0..1): tone on its luminance, then saturation on its chroma.
     *
     * @return {@code rgb}
     */
    public static float[] grade(float[] rgb, float contrast, float shadowDepth, int saturationPercent) {
        float r = LightingMath.clamp01(rgb[0]);
        float g = LightingMath.clamp01(rgb[1]);
        float b = LightingMath.clamp01(rgb[2]);
        float luma = luma(r, g, b);
        if (luma > 0.0001F && luma < 0.9999F) {
            float shaped = tone(luma, contrast, shadowDepth);
            float scale = shaped / luma;
            r *= scale;
            g *= scale;
            b *= scale;
            luma = shaped;
        }
        float cr = r - luma;
        float cg = g - luma;
        float cb = b - luma;
        float saturation = saturation(saturationPercent);
        if (saturation <= 1F) {
            r = luma + cr * saturation;
            g = luma + cg * saturation;
            b = luma + cb * saturation;
        } else {
            float spread = Math.max(cr, Math.max(cg, cb)) - Math.min(cr, Math.min(cg, cb));
            float wanted = 1F + (saturation - 1F) * (1F + VIBRANCE * (1F - spread));
            float gain = softGain(wanted, Math.min(room(luma, cr), Math.min(room(luma, cg), room(luma, cb))));
            r = luma + cr * gain;
            g = luma + cg * gain;
            b = luma + cb * gain;
            float top = Math.max(r, Math.max(g, b));
            float bottom = Math.min(r, Math.min(g, b));
            float rest = softGain(1F + EDGE_CARRY * (wanted / gain - 1F), top / Math.max(top - bottom, 0.00001F));
            r = top - (top - r) * rest;
            g = top - (top - g) * rest;
            b = top - (top - b) * rest;
        }
        rgb[0] = LightingMath.clamp01(r);
        rgb[1] = LightingMath.clamp01(g);
        rgb[2] = LightingMath.clamp01(b);
        return rgb;
    }

    public static float luma(float r, float g, float b) {
        return r * LUMA_R + g * LUMA_G + b * LUMA_B;
    }

    /** Approaches {@code limit} smoothly instead of crossing it: 1 stays 1 and small boosts pass through. */
    static float softGain(float wanted, float limit) {
        if (wanted <= 1F || limit <= 1.0001F) {
            return Math.min(wanted, Math.max(limit, 1F));
        }
        float room = Math.min(limit, 64F) - 1F;
        return 1F + room * (1F - (float) Math.exp(-(wanted - 1F) / room));
    }

    /** Largest gain one chroma component can take before its channel leaves 0..1. */
    private static float room(float luma, float chroma) {
        float up = (1F - luma) / Math.max(chroma, 0.00001F);
        float down = luma / Math.max(-chroma, 0.00001F);
        return Math.min(up, down);
    }

    private static float smoothstep(float edge, float value) {
        float t = LightingMath.clamp01(value / edge);
        return t * t * (3F - 2F * t);
    }
}

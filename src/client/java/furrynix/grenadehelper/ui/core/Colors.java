package furrynix.grenadehelper.ui.core;

/** ARGB colour helpers shared by the menu and the HUD. */
public final class Colors {
    private Colors() {
    }

    public static int alpha(int argb) {
        return (argb >>> 24) & 0xFF;
    }

    public static int rgb(int argb) {
        return argb & 0xFFFFFF;
    }

    /** Replaces alpha with {@code alpha} (0-255). */
    public static int withAlpha(int argb, int alpha) {
        return (argb & 0xFFFFFF) | (clamp255(alpha) << 24);
    }

    /** Replaces alpha with a percentage (0-100). */
    public static int pct(int rgb, double percent) {
        return withAlpha(rgb, (int) Math.round(percent * 2.55));
    }

    /** Multiplies the existing alpha by {@code factor}. */
    public static int mulAlpha(int argb, float factor) {
        if (factor >= 0.999F) {
            return argb;
        }
        return withAlpha(argb, Math.round(alpha(argb) * Math.max(0F, factor)));
    }

    public static int mix(int a, int b, double t) {
        double k = Math.max(0, Math.min(1, t));
        int aa = alpha(a), ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = alpha(b), br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (clamp255((int) Math.round(aa + (ba - aa) * k)) << 24)
                | (clamp255((int) Math.round(ar + (br - ar) * k)) << 16)
                | (clamp255((int) Math.round(ag + (bg - ag) * k)) << 8)
                | clamp255((int) Math.round(ab + (bb - ab) * k));
    }

    /** Mixes RGB only and keeps the alpha of {@code base}. */
    public static int mixRgb(int base, int tint, double t) {
        return withAlpha(mix(base | 0xFF000000, tint | 0xFF000000, t), alpha(base));
    }

    public static double relativeLuminance(int argb) {
        return 0.2126 * linear((argb >> 16) & 0xFF) + 0.7152 * linear((argb >> 8) & 0xFF) + 0.0722 * linear(argb & 0xFF);
    }

    public static double contrast(int a, int b) {
        double la = relativeLuminance(a) + 0.05;
        double lb = relativeLuminance(b) + 0.05;
        return Math.max(la, lb) / Math.min(la, lb);
    }

    /** @return {h 0..1, s 0..1, l 0..1} */
    public static float[] toHsl(int argb) {
        float r = ((argb >> 16) & 0xFF) / 255F, g = ((argb >> 8) & 0xFF) / 255F, b = (argb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float h, s, l = (max + min) / 2F;
        if (max == min) {
            h = 0F;
            s = 0F;
        } else {
            float d = max - min;
            s = l > 0.5F ? d / (2F - max - min) : d / (max + min);
            if (max == r) {
                h = (g - b) / d + (g < b ? 6F : 0F);
            } else if (max == g) {
                h = (b - r) / d + 2F;
            } else {
                h = (r - g) / d + 4F;
            }
            h /= 6F;
        }
        return new float[] {h, s, l};
    }

    public static int fromHsl(float h, float s, float l, int alpha) {
        float r, g, b;
        if (s == 0F) {
            r = g = b = l;
        } else {
            float q = l < 0.5F ? l * (1F + s) : l + s - l * s;
            float p = 2F * l - q;
            r = hue(p, q, h + 1F / 3F);
            g = hue(p, q, h);
            b = hue(p, q, h - 1F / 3F);
        }
        return (clamp255(alpha) << 24) | (Math.round(r * 255F) << 16) | (Math.round(g * 255F) << 8) | Math.round(b * 255F);
    }

    /** Sets HSL lightness, clamped to [0.02, 0.98]. */
    public static int withLightness(int argb, float lightness) {
        float[] hsl = toHsl(argb);
        return fromHsl(hsl[0], hsl[1], Math.max(0.02F, Math.min(0.98F, lightness)), alpha(argb));
    }

    /** HSV (h,s,v in 0..1) to opaque ARGB; used by the colour picker. */
    public static int fromHsv(float h, float s, float v) {
        float hh = (h - (float) Math.floor(h)) * 6F;
        int i = (int) Math.floor(hh);
        float f = hh - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return 0xFF000000 | (Math.round(r * 255F) << 16) | (Math.round(g * 255F) << 8) | Math.round(b * 255F);
    }

    /** @return {h, s, v} in 0..1. */
    public static float[] toHsv(int argb) {
        float r = ((argb >> 16) & 0xFF) / 255F, g = ((argb >> 8) & 0xFF) / 255F, b = (argb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = 0F;
        if (d > 0F) {
            if (max == r) {
                h = ((g - b) / d) % 6F;
            } else if (max == g) {
                h = (b - r) / d + 2F;
            } else {
                h = (r - g) / d + 4F;
            }
            h /= 6F;
            if (h < 0F) {
                h += 1F;
            }
        }
        return new float[] {h, max == 0F ? 0F : d / max, max};
    }

    private static float hue(float p, float q, float t) {
        if (t < 0F) {
            t += 1F;
        }
        if (t > 1F) {
            t -= 1F;
        }
        if (t < 1F / 6F) {
            return p + (q - p) * 6F * t;
        }
        if (t < 0.5F) {
            return q;
        }
        if (t < 2F / 3F) {
            return p + (q - p) * (2F / 3F - t) * 6F;
        }
        return p;
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static int clamp255(int value) {
        return Math.max(0, Math.min(255, value));
    }
}

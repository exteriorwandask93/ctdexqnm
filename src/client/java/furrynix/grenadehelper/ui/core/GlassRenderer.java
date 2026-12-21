package furrynix.grenadehelper.ui.core;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * Liquid-glass primitives drawn with tinted nine-slice GUI sprites (§6.1). Sprites are white with shape in alpha,
 * so every call passes the final ARGB tint; callers multiply their own fade alpha into it.
 */
public final class GlassRenderer {
    private static final int[] RADII = {2, 3, 4, 5, 6, 8, 10};
    private static final Identifier[] PANEL = new Identifier[RADII.length];
    private static final Identifier[] STROKE = new Identifier[RADII.length];
    private static final Identifier[] RING = new Identifier[RADII.length];
    private static final Identifier NOISE = sprite("glass/noise");

    static {
        for (int i = 0; i < RADII.length; i++) {
            PANEL[i] = sprite("glass/panel_r" + RADII[i]);
            STROKE[i] = sprite("glass/stroke_r" + RADII[i]);
            RING[i] = sprite("glass/ring_r" + RADII[i]);
        }
    }

    public enum Shadow {
        CARD("glass/shadow_card", 8, 8, 2),
        POPOVER("glass/shadow_popover", 12, 8, 4),
        MODAL("glass/shadow_modal", 20, 10, 6),
        GLOW("glass/glow_r6", 6, 6, 0);

        final Identifier id;
        final int extent;
        final int radius;
        final int offsetY;

        Shadow(String path, int extent, int radius, int offsetY) {
            this.id = sprite(path);
            this.extent = extent;
            this.radius = radius;
            this.offsetY = offsetY;
        }
    }

    private GlassRenderer() {
    }

    public static Identifier sprite(String path) {
        return Identifier.of("furrynixclient", path);
    }

    private static int radiusIndex(int radius, int w, int h) {
        int max = Math.min(radius, Math.min(w, h) / 2);
        int index = 0;
        for (int i = 0; i < RADII.length; i++) {
            if (RADII[i] <= max) {
                index = i;
            }
        }
        return index;
    }

    private static boolean skip(int w, int h, int color) {
        return w <= 0 || h <= 0 || Colors.alpha(color) == 0;
    }

    public enum Shape { PANEL, STROKE, RING }

    /** Nine-slice sprite used for a rounded shape; its slice border equals {@link #sliceBorder}. */
    static Identifier shapeSprite(Shape shape, int radius, int w, int h) {
        int index = radiusIndex(radius, w, h);
        return switch (shape) {
            case PANEL -> PANEL[index];
            case STROKE -> STROKE[index];
            case RING -> RING[index];
        };
    }

    static int sliceBorder(int radius, int w, int h) {
        return RADII[radiusIndex(radius, w, h)];
    }

    /** Rounded border {@code width} px thick (0 = none), drawn as nested 1 px strokes. */
    public static void border(DrawContext context, int x, int y, int w, int h, int radius, int width, int color) {
        for (int i = 0; i < width; i++) {
            stroke(context, x + i, y + i, w - i * 2, h - i * 2, Math.max(0, radius - i), color);
        }
    }

    /** Filled rounded rectangle. A radius of 0 falls back to a plain fill. */
    public static void panel(DrawContext context, int x, int y, int w, int h, int radius, int color) {
        if (skip(w, h, color)) {
            return;
        }
        if (radius <= 0 || w < 4 || h < 4) {
            context.fill(x, y, x + w, y + h, color);
            return;
        }
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, PANEL[radiusIndex(radius, w, h)], x, y, w, h, color);
    }

    /** 1 px rounded border with the baked top-to-bottom specular gradient. */
    public static void stroke(DrawContext context, int x, int y, int w, int h, int radius, int color) {
        if (skip(w, h, color)) {
            return;
        }
        if (radius <= 0 || w < 4 || h < 4) {
            outline(context, x, y, w, h, color);
            return;
        }
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, STROKE[radiusIndex(radius, w, h)], x, y, w, h, color);
    }

    /** 1 px rounded border with uniform alpha (focus rings, selection, validation). */
    public static void ring(DrawContext context, int x, int y, int w, int h, int radius, int color) {
        if (skip(w, h, color)) {
            return;
        }
        if (radius <= 0 || w < 4 || h < 4) {
            outline(context, x, y, w, h, color);
            return;
        }
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, RING[radiusIndex(radius, w, h)], x, y, w, h, color);
    }

    public static void outline(DrawContext context, int x, int y, int w, int h, int color) {
        context.fill(x, y, x + w, y + 1, color);
        context.fill(x, y + h - 1, x + w, y + h, color);
        context.fill(x, y + 1, x + 1, y + h - 1, color);
        context.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Glass surface: fill + specular edge. */
    public static void glass(DrawContext context, int x, int y, int w, int h, int radius, int fill, int specular) {
        panel(context, x, y, w, h, radius, fill);
        stroke(context, x, y, w, h, radius, specular);
    }

    public static void shadow(DrawContext context, Shadow kind, int x, int y, int w, int h, float alpha) {
        shadowTinted(context, kind, x, y, w, h, Colors.withAlpha(0x000000, Math.round(alpha * 255F)));
    }

    public static void shadowTinted(DrawContext context, Shadow kind, int x, int y, int w, int h, int color) {
        if (skip(w, h, color)) {
            return;
        }
        int e = kind.extent;
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, kind.id, x - e, y - e + kind.offsetY, w + e * 2, h + e * 2, color);
    }

    public static void glow(DrawContext context, int x, int y, int w, int h, int color) {
        shadowTinted(context, Shadow.GLOW, x, y, w, h, color);
    }

    /** Frost noise tiled over a rect, inset 3 px so it stays inside rounded corners. */
    public static void noise(DrawContext context, int x, int y, int w, int h, int alpha) {
        if (alpha <= 0 || w <= 6 || h <= 6) {
            return;
        }
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, NOISE, x + 3, y + 3, w - 6, h - 6, Colors.withAlpha(0xFFFFFF, alpha));
    }

    /** Shell sheen: white 4% to 0% over the top 30% of the height. */
    public static void sheen(DrawContext context, int x, int y, int w, int h, int radius, float alpha) {
        int top = y + 1;
        int bottom = y + Math.round(h * 0.30F);
        context.fillGradient(x + radius / 2 + 1, top, x + w - radius / 2 - 1, bottom,
                Colors.withAlpha(0xFFFFFF, Math.round(10 * alpha)), 0x00FFFFFF);
    }

    /** Focus ring: 1 px at 2 px offset (accent 90%) plus a 2 px outer halo (accent 25%). */
    public static void focusRing(DrawContext context, int x, int y, int w, int h, int radius, ThemeTokens theme, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        ring(context, x - 2, y - 2, w + 4, h + 4, radius + 2, Colors.mulAlpha(theme.focus, alpha));
        ring(context, x - 3, y - 3, w + 6, h + 6, radius + 3, Colors.mulAlpha(theme.focusOuter, alpha));
        ring(context, x - 4, y - 4, w + 8, h + 8, radius + 4, Colors.mulAlpha(theme.focusOuter, alpha * 0.6F));
    }

    public static void hDivider(DrawContext context, int x1, int x2, int y, int color) {
        context.fill(x1, y, x2, y + 1, color);
    }

    public static void vDivider(DrawContext context, int x, int y1, int y2, int color) {
        context.fill(x, y1, x + 1, y2, color);
    }
}

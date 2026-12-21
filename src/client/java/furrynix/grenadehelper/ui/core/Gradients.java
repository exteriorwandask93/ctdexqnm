package furrynix.grenadehelper.ui.core;

import furrynix.grenadehelper.config.UiSettings;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.Identifier;

/**
 * Two-colour linear gradients on the rounded glass shapes. The nine-slice sprite is emitted as nine quads with
 * per-vertex colours; linear gradients interpolate exactly across quads, so the result is seamless at any size.
 */
public final class Gradients {
    /** Pixel density of the glass sprites (texels per GUI pixel), see tools/assets/generate_sprites.py. */
    private static final float GLASS_TEXELS_PER_PX = 4F;

    private Gradients() {
    }

    public record Spec(int from, int to, UiSettings.GradientDirection direction, float shift) {
        public int at(float fx, float fy) {
            float t = switch (direction) {
                case HORIZONTAL -> fx;
                case VERTICAL -> fy;
                case DIAGONAL -> (fx + fy) * 0.5F;
            };
            return Colors.mix(from, to, Math.max(0F, Math.min(1F, t + shift)));
        }

        public Spec mulAlpha(float factor) {
            return new Spec(Colors.mulAlpha(from, factor), Colors.mulAlpha(to, factor), direction, shift);
        }

        public Spec withAlphaOf(int argb) {
            int alpha = Colors.alpha(argb);
            return new Spec(Colors.withAlpha(from, alpha), Colors.withAlpha(to, alpha), direction, shift);
        }

        public Spec lighter(float amount) {
            return new Spec(Colors.mix(from, Colors.withAlpha(0xFFFFFF, Colors.alpha(from)), amount),
                    Colors.mix(to, Colors.withAlpha(0xFFFFFF, Colors.alpha(to)), amount), direction, shift);
        }

        public Spec darker(float amount) {
            return new Spec(Colors.mix(from, Colors.withAlpha(0x000000, Colors.alpha(from)), amount),
                    Colors.mix(to, Colors.withAlpha(0x000000, Colors.alpha(to)), amount), direction, shift);
        }
    }

    public static void panel(DrawContext context, int x, int y, int w, int h, int radius, Spec spec) {
        shape(context, GlassRenderer.Shape.PANEL, x, y, w, h, radius, spec);
    }

    public static void ring(DrawContext context, int x, int y, int w, int h, int radius, Spec spec) {
        shape(context, GlassRenderer.Shape.RING, x, y, w, h, radius, spec);
    }

    public static void shape(DrawContext context, GlassRenderer.Shape shape, int x, int y, int w, int h, int radius, Spec spec) {
        if (w <= 0 || h <= 0 || Colors.alpha(spec.from()) == 0 && Colors.alpha(spec.to()) == 0) {
            return;
        }
        if (radius <= 0 || w < 4 || h < 4) {
            GuiQuads quads = GuiQuads.colored();
            if (shape == GlassRenderer.Shape.PANEL) {
                rect(quads, x, y, x + w, y + h, x, y, w, h, spec);
            } else {
                rect(quads, x, y, x + w, y + 1, x, y, w, h, spec);
                rect(quads, x, y + h - 1, x + w, y + h, x, y, w, h, spec);
                rect(quads, x, y + 1, x + 1, y + h - 1, x, y, w, h, spec);
                rect(quads, x + w - 1, y + 1, x + w, y + h - 1, x, y, w, h, spec);
            }
            quads.submit(context);
            return;
        }
        Identifier id = GlassRenderer.shapeSprite(shape, radius, w, h);
        Sprite sprite = GuiQuads.sprite(id);
        float logical = sprite.getContents().getWidth() / GLASS_TEXELS_PER_PX;
        int border = GlassRenderer.sliceBorder(radius, w, h);
        float du = (sprite.getMaxU() - sprite.getMinU()) * border / logical;
        float dv = (sprite.getMaxV() - sprite.getMinV()) * border / logical;
        float[] xs = new float[4];
        float[] ys = new float[4];
        float[] us = new float[4];
        float[] vs = new float[4];
        xs[0] = x;
        xs[1] = x + border;
        xs[2] = x + w - border;
        xs[3] = x + w;
        ys[0] = y;
        ys[1] = y + border;
        ys[2] = y + h - border;
        ys[3] = y + h;
        us[0] = sprite.getMinU();
        us[1] = sprite.getMinU() + du;
        us[2] = sprite.getMaxU() - du;
        us[3] = sprite.getMaxU();
        vs[0] = sprite.getMinV();
        vs[1] = sprite.getMinV() + dv;
        vs[2] = sprite.getMaxV() - dv;
        vs[3] = sprite.getMaxV();
        int[] colors = new int[16];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                colors[i * 4 + j] = spec.at((xs[i] - x) / w, (ys[j] - y) / h);
            }
        }
        GuiQuads quads = GuiQuads.textured();
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                quads.add(xs[i], ys[j], xs[i + 1], ys[j + 1], us[i], vs[j], us[i + 1], vs[j + 1],
                        colors[i * 4 + j], colors[i * 4 + j + 1], colors[(i + 1) * 4 + j + 1], colors[(i + 1) * 4 + j]);
            }
        }
        quads.submit(context);
    }

    private static void rect(GuiQuads quads, float x1, float y1, float x2, float y2, int x, int y, int w, int h, Spec spec) {
        float fx1 = (x1 - x) / w;
        float fx2 = (x2 - x) / w;
        float fy1 = (y1 - y) / h;
        float fy2 = (y2 - y) / h;
        quads.add(x1, y1, x2, y2, 0F, 0F, 0F, 0F, spec.at(fx1, fy1), spec.at(fx1, fy2), spec.at(fx2, fy2), spec.at(fx2, fy1));
    }
}

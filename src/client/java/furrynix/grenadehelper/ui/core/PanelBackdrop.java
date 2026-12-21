package furrynix.grenadehelper.ui.core;

import furrynix.grenadehelper.config.UiSettings;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in menu background textures drawn inside the shell. Tiled patterns sample pixel-aligned atlas sprites (crisp
 * at every GUI scale); the ambient mesh is a bilinear colour grid. Both are clipped to the rounded shell analytically
 * (one rect for the body plus one per corner row), so no scissor or render target is needed and nothing is allocated
 * on the GPU per frame.
 */
public final class PanelBackdrop {
    private static final Map<UiSettings.BackgroundTexture, Identifier> SPRITES = new EnumMap<>(UiSettings.BackgroundTexture.class);
    private static final int MESH_COLS = 4;
    private static final int MESH_ROWS = 3;
    private static final int MESH_PALETTE = 4;

    static {
        SPRITES.put(UiSettings.BackgroundTexture.GRAIN, GlassRenderer.sprite("pattern/grain"));
        SPRITES.put(UiSettings.BackgroundTexture.DOTS, GlassRenderer.sprite("pattern/dots"));
        SPRITES.put(UiSettings.BackgroundTexture.BLUEPRINT, GlassRenderer.sprite("pattern/blueprint"));
        SPRITES.put(UiSettings.BackgroundTexture.HATCH, GlassRenderer.sprite("pattern/hatch"));
        SPRITES.put(UiSettings.BackgroundTexture.CARBON, GlassRenderer.sprite("pattern/carbon"));
    }

    private PanelBackdrop() {
    }

    public static void draw(DrawContext context, int x, int y, int w, int h, int radius, ThemeTokens t, float alpha) {
        if (t.texture == null || t.texture == UiSettings.BackgroundTexture.NONE || t.textureOpacity <= 0 || alpha <= 0.01F || w < 8 || h < 8) {
            return;
        }
        // Inset by the border so the pattern never paints over the rim.
        int inset = Math.max(1, t.borderWidth);
        List<int[]> clip = roundedClip(x + inset, y + inset, w - inset * 2, h - inset * 2, Math.max(0, radius - inset));
        if (t.texture == UiSettings.BackgroundTexture.MESH) {
            mesh(context, clip, x, y, w, h, t, alpha);
        } else {
            tiles(context, clip, x, y, t, alpha);
        }
    }

    /** Rects {x0, y0, x1, y1} covering a rounded rectangle: the straight body plus inset rows for each corner row. */
    public static List<int[]> roundedClip(int x, int y, int w, int h, int radius) {
        List<int[]> rects = new ArrayList<>();
        if (w <= 0 || h <= 0) {
            return rects;
        }
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        if (h - 2 * r > 0) {
            rects.add(new int[]{x, y + r, x + w, y + h - r});
        }
        for (int i = 0; i < r; i++) {
            double dy = r - (i + 0.5);
            int insetPx = (int) Math.ceil(r - Math.sqrt(Math.max(0.0, (double) r * r - dy * dy)) - 1e-6);
            if (w - 2 * insetPx <= 0) {
                continue;
            }
            rects.add(new int[]{x + insetPx, y + i, x + w - insetPx, y + i + 1});
            rects.add(new int[]{x + insetPx, y + h - 1 - i, x + w - insetPx, y + h - i});
        }
        return rects;
    }

    private static void tiles(DrawContext context, List<int[]> clip, int originX, int originY, ThemeTokens t, float alpha) {
        Identifier id = SPRITES.get(t.texture);
        if (id == null) {
            return;
        }
        Sprite sprite = GuiQuads.sprite(id);
        float tile = Math.max(4F, sprite.getContents().getWidth() * t.textureScale / 100F);
        int color = Colors.withAlpha(t.textPrimary, Math.round(255F * t.textureOpacity / 100F * 0.45F * alpha));
        float minU = sprite.getMinU();
        float minV = sprite.getMinV();
        float spanU = sprite.getMaxU() - minU;
        float spanV = sprite.getMaxV() - minV;
        GuiQuads quads = GuiQuads.textured();
        for (int[] rect : clip) {
            int cx0 = (int) Math.floor((rect[0] - originX) / tile);
            int cx1 = (int) Math.ceil((rect[2] - originX) / tile);
            int cy0 = (int) Math.floor((rect[1] - originY) / tile);
            int cy1 = (int) Math.ceil((rect[3] - originY) / tile);
            for (int cy = cy0; cy < cy1; cy++) {
                float ty = originY + cy * tile;
                float y1 = Math.max(rect[1], ty);
                float y2 = Math.min(rect[3], ty + tile);
                if (y2 <= y1) {
                    continue;
                }
                for (int cx = cx0; cx < cx1; cx++) {
                    float tx = originX + cx * tile;
                    float x1 = Math.max(rect[0], tx);
                    float x2 = Math.min(rect[2], tx + tile);
                    if (x2 <= x1) {
                        continue;
                    }
                    quads.add(x1, y1, x2, y2,
                            minU + spanU * (x1 - tx) / tile, minV + spanV * (y1 - ty) / tile,
                            minU + spanU * (x2 - tx) / tile, minV + spanV * (y2 - ty) / tile,
                            color, color, color, color);
                }
            }
        }
        quads.submit(context);
    }

    /** Soft multi-stop mesh: a coarse grid of accent / secondary / blended stops with varying alpha. */
    private static void mesh(DrawContext context, List<int[]> clip, int x, int y, int w, int h, ThemeTokens t, float alpha) {
        int[] palette = new int[MESH_PALETTE];
        palette[0] = t.accent;
        palette[1] = t.accent2;
        palette[2] = Colors.mix(t.accent, t.accent2, 0.5);
        palette[3] = Colors.mix(t.accent2, t.textPrimary, 0.35);
        float strength = t.textureOpacity / 100F * 0.55F * alpha;
        double time = t.animated() ? AnimClock.now() / 2600.0 : 0.0;
        int[] grid = new int[(MESH_COLS + 1) * (MESH_ROWS + 1)];
        for (int j = 0; j <= MESH_ROWS; j++) {
            for (int i = 0; i <= MESH_COLS; i++) {
                int index = (i * 3 + j * 2) % MESH_PALETTE;
                double wave = 0.5 + 0.5 * Math.sin(i * 1.7 + j * 2.3 + time);
                float a = strength * (float) (0.15 + 0.85 * wave * wave);
                grid[j * (MESH_COLS + 1) + i] = Colors.withAlpha(palette[index], Math.round(255F * a));
            }
        }
        float cellW = w / (float) MESH_COLS;
        float cellH = h / (float) MESH_ROWS;
        GuiQuads quads = GuiQuads.colored();
        for (int[] rect : clip) {
            for (int j = 0; j < MESH_ROWS; j++) {
                float cy1 = y + j * cellH;
                float y1 = Math.max(rect[1], cy1);
                float y2 = Math.min(rect[3], cy1 + cellH);
                if (y2 <= y1) {
                    continue;
                }
                for (int i = 0; i < MESH_COLS; i++) {
                    float cx1 = x + i * cellW;
                    float x1 = Math.max(rect[0], cx1);
                    float x2 = Math.min(rect[2], cx1 + cellW);
                    if (x2 <= x1) {
                        continue;
                    }
                    int c00 = grid[j * (MESH_COLS + 1) + i];
                    int c10 = grid[j * (MESH_COLS + 1) + i + 1];
                    int c01 = grid[(j + 1) * (MESH_COLS + 1) + i];
                    int c11 = grid[(j + 1) * (MESH_COLS + 1) + i + 1];
                    float u1 = (x1 - cx1) / cellW;
                    float u2 = (x2 - cx1) / cellW;
                    float v1 = (y1 - cy1) / cellH;
                    float v2 = (y2 - cy1) / cellH;
                    quads.add(x1, y1, x2, y2, 0F, 0F, 0F, 0F,
                            bilinear(c00, c10, c01, c11, u1, v1), bilinear(c00, c10, c01, c11, u1, v2),
                            bilinear(c00, c10, c01, c11, u2, v2), bilinear(c00, c10, c01, c11, u2, v1));
                }
            }
        }
        quads.submit(context);
    }

    private static int bilinear(int c00, int c10, int c01, int c11, float u, float v) {
        return Colors.mix(Colors.mix(c00, c10, u), Colors.mix(c01, c11, u), v);
    }
}

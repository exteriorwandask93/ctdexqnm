package furrynix.grenadehelper.ui.core;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.util.Atlases;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;

/**
 * The light that travels around a window's rounded border: a crisp 1 px highlight with a long tail and a soft bloom
 * at its head, drawn on the window's own ring sprite so it follows the corners exactly.
 * <p>
 * The position advances by the clamped frame time, so the sweep is frame-rate independent and never jumps after a
 * stall. With reduced motion it stops and stays as a faint sheen on the top edge. One instance belongs to one
 * window and is drawn once per frame: its quads live in arrays allocated up front and are handed to the GUI renderer
 * as one reused batch, so a steady frame allocates nothing here.
 */
public final class BorderBeam {
    /** Time for one lap in ms. */
    public static final float PERIOD_MS = 7600F;
    private static final Identifier SOFT = GlassRenderer.sprite("particles/soft");
    private static final int MAX_QUADS = 448;
    private static final float GLASS_TEXELS_PER_PX = 4F;

    private final float[] geometry = new float[MAX_QUADS * 8];
    private final int[] colors = new int[MAX_QUADS * 4];
    private final Batch batch = new Batch();
    private int count;
    private float phase = 0.06F;

    // Perimeter of the current frame, clockwise from the left end of the top edge.
    private float perimeter;
    private float head;
    private float tail;
    private float lead;
    private float strength;
    private int rgb;

    /** Advances the sweep; call once per frame with the clamped frame time. */
    public void advance(float dtMs) {
        if (!AnimClock.reduceMotion()) {
            phase = (phase + AnimClock.clampDt(dtMs) / PERIOD_MS) % 1F;
        }
    }

    /** Position along the perimeter, 0..1. */
    public float phase() {
        return phase;
    }

    public void render(DrawContext context, int x, int y, int w, int h, int radius, int color, float alpha) {
        if (w < 24 || h < 24 || alpha <= 0.01F) {
            return;
        }
        int r = Math.max(2, Math.min(radius, Math.min(w, h) / 2 - 2));
        Sprite ring = GuiQuads.sprite(GlassRenderer.shapeSprite(GlassRenderer.Shape.RING, r, w, h));
        int border = GlassRenderer.sliceBorder(r, w, h);
        float logical = ring.getContents().getWidth() / GLASS_TEXELS_PER_PX;
        float du = (ring.getMaxU() - ring.getMinU()) * border / logical;
        float dv = (ring.getMaxV() - ring.getMinV()) * border / logical;
        float u0 = ring.getMinU();
        float u1 = u0 + du;
        float u3 = ring.getMaxU();
        float u2 = u3 - du;
        float v0 = ring.getMinV();
        float v1 = v0 + dv;
        float v3 = ring.getMaxV();
        float v2 = v3 - dv;
        float um = (u1 + u2) * 0.5F;
        float vm = (v1 + v2) * 0.5F;

        float edgeW = w - border * 2F;
        float edgeH = h - border * 2F;
        float arc = (float) (Math.PI * 0.5) * border;
        perimeter = 2F * edgeW + 2F * edgeH + 4F * arc;
        boolean still = AnimClock.reduceMotion();
        // Reduced motion: a symmetric, dimmer highlight resting on the middle of the top edge.
        head = still ? edgeW * 0.5F : phase * perimeter;
        tail = perimeter * (still ? 0.07F : 0.15F);
        lead = perimeter * (still ? 0.07F : 0.022F);
        strength = alpha * (still ? 0.45F : 1F);
        rgb = color & 0xFFFFFF;
        count = 0;

        float step = Math.max(6F, perimeter / 300F);
        float s = 0F;
        // top edge, left to right
        s = edge(x + border, y, edgeW, border, true, false, s, step, um, v0, um, v1);
        s = corner(x + w - border, y, border, s, arc, u2, v0, u3, v1, 0);
        // right edge, top to bottom
        s = edge(x + w - border, y + border, edgeH, border, false, false, s, step, u2, vm, u3, vm);
        s = corner(x + w - border, y + h - border, border, s, arc, u2, v2, u3, v3, 1);
        // bottom edge, right to left
        s = edge(x + border, y + h - border, edgeW, border, true, true, s, step, um, v2, um, v3);
        s = corner(x, y + h - border, border, s, arc, u0, v2, u1, v3, 2);
        // left edge, bottom to top
        s = edge(x, y + border, edgeH, border, false, true, s, step, u0, vm, u1, vm);
        corner(x, y, border, s, arc, u0, v0, u1, v1, 3);

        bloom(x, y, w, h, border, edgeW, edgeH, arc);
        if (count > 0) {
            batch.submit(context, x - 40, y - 40, w + 80, h + 80);
        }
    }

    /** Light at perimeter position {@code s}: a long tail behind the head and a short falloff ahead of it. */
    private int light(float s) {
        float behind = head - s;
        if (behind < 0F) {
            behind += perimeter;
        }
        float ahead = perimeter - behind;
        float intensity = Math.max((float) Math.exp(-behind / tail), (float) Math.exp(-ahead / lead));
        int a = Math.round(255F * Math.min(1F, intensity * strength));
        return a << 24 | rgb;
    }

    private float edge(float x, float y, float length, int thickness, boolean horizontal, boolean reversed, float s, float step,
                       float ua, float va, float ub, float vb) {
        int pieces = Math.max(1, (int) Math.ceil(length / step));
        float piece = length / pieces;
        for (int i = 0; i < pieces; i++) {
            float sa = s + i * piece;
            float sb = sa + piece;
            int ca = light(sa);
            int cb = light(sb);
            if ((ca >>> 24) < 2 && (cb >>> 24) < 2) {
                continue;
            }
            float from = reversed ? length - (i + 1) * piece : i * piece;
            int first = reversed ? cb : ca;
            int second = reversed ? ca : cb;
            if (horizontal) {
                quad(x + from, y, x + from + piece, y + thickness, ua, va, ub, vb, first, first, second, second);
            } else {
                quad(x, y + from, x + thickness, y + from + piece, ua, va, ub, vb, first, second, second, first);
            }
        }
        return s + length;
    }

    /** One corner cell of the nine-slice; {@code turn}: 0 top-right, 1 bottom-right, 2 bottom-left, 3 top-left. */
    private float corner(float x, float y, int size, float s, float arc, float ua, float va, float ub, float vb, int turn) {
        int in = light(s);
        int out = light(s + arc);
        if ((in >>> 24) >= 2 || (out >>> 24) >= 2) {
            int mid = light(s + arc * 0.5F);
            // Vertex order: top-left, bottom-left, bottom-right, top-right. The arc enters at one cell corner and
            // leaves at the opposite one; the other two take the midpoint so the blend runs along the curve.
            switch (turn) {
                case 0 -> quad(x, y, x + size, y + size, ua, va, ub, vb, in, mid, out, mid);
                case 1 -> quad(x, y, x + size, y + size, ua, va, ub, vb, mid, out, mid, in);
                case 2 -> quad(x, y, x + size, y + size, ua, va, ub, vb, out, mid, in, mid);
                default -> quad(x, y, x + size, y + size, ua, va, ub, vb, mid, in, mid, out);
            }
        }
        return s + arc;
    }

    /** Soft glow centred on the head of the beam. */
    private void bloom(int x, int y, int w, int h, int border, float edgeW, float edgeH, float arc) {
        float s = head;
        float px;
        float py;
        if (s < edgeW) {
            px = x + border + s;
            py = y;
        } else if ((s -= edgeW) < arc) {
            double a = -Math.PI * 0.5 + s / arc * Math.PI * 0.5;
            px = x + w - border + (float) Math.cos(a) * border;
            py = y + border + (float) Math.sin(a) * border;
        } else if ((s -= arc) < edgeH) {
            px = x + w;
            py = y + border + s;
        } else if ((s -= edgeH) < arc) {
            double a = s / arc * Math.PI * 0.5;
            px = x + w - border + (float) Math.cos(a) * border;
            py = y + h - border + (float) Math.sin(a) * border;
        } else if ((s -= arc) < edgeW) {
            px = x + w - border - s;
            py = y + h;
        } else if ((s -= edgeW) < arc) {
            double a = Math.PI * 0.5 + s / arc * Math.PI * 0.5;
            px = x + border + (float) Math.cos(a) * border;
            py = y + h - border + (float) Math.sin(a) * border;
        } else if ((s -= arc) < edgeH) {
            px = x;
            py = y + h - border - s;
        } else {
            double a = Math.PI + (s - edgeH) / arc * Math.PI * 0.5;
            px = x + border + (float) Math.cos(a) * border;
            py = y + border + (float) Math.sin(a) * border;
        }
        Sprite soft = GuiQuads.sprite(SOFT);
        int glow = Math.round(255F * 0.20F * strength) << 24 | rgb;
        float half = 26F;
        quad(px - half, py - half, px + half, py + half, soft.getMinU(), soft.getMinV(), soft.getMaxU(), soft.getMaxV(), glow, glow, glow, glow);
        int core = Math.round(255F * 0.55F * strength) << 24 | rgb;
        quad(px - 5F, py - 5F, px + 5F, py + 5F, soft.getMinU(), soft.getMinV(), soft.getMaxU(), soft.getMaxV(), core, core, core, core);
    }

    private void quad(float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int tl, int bl, int br, int tr) {
        if (count >= MAX_QUADS) {
            return;
        }
        int g = count * 8;
        geometry[g] = x1;
        geometry[g + 1] = y1;
        geometry[g + 2] = x2;
        geometry[g + 3] = y2;
        geometry[g + 4] = u1;
        geometry[g + 5] = v1;
        geometry[g + 6] = u2;
        geometry[g + 7] = v2;
        int c = count * 4;
        colors[c] = tl;
        colors[c + 1] = bl;
        colors[c + 2] = br;
        colors[c + 3] = tr;
        count++;
    }

    /** The reused GUI element: same vertex layout as {@link GuiQuads}, but nothing is copied or reallocated. */
    private final class Batch implements SimpleGuiElementRenderState {
        private final Matrix3x2f pose = new Matrix3x2f();
        private ScreenRect scissor;
        private ScreenRect bounds;
        private ScreenRect visible;
        private TextureSetup texture;
        private GpuTextureView textureView;
        private int bx;
        private int by;
        private int bw;
        private int bh;
        private boolean identityBounds;

        void submit(DrawContext context, int x, int y, int w, int h) {
            pose.set(context.getMatrices());
            boolean identity = pose.m00 == 1F && pose.m11 == 1F && pose.m01 == 0F && pose.m10 == 0F && pose.m20 == 0F && pose.m21 == 0F;
            if (bounds == null || !identity || !identityBounds || bx != x || by != y || bw != w || bh != h) {
                ScreenRect raw = new ScreenRect(x, y, w, h);
                bounds = identity ? raw : raw.transformEachVertex(pose);
                bx = x;
                by = y;
                bw = w;
                bh = h;
                identityBounds = identity;
            }
            scissor = context.scissorStack.peekLast();
            visible = scissor == null ? bounds : scissor.intersection(bounds);
            if (visible == null) {
                return;
            }
            AbstractTexture atlas = MinecraftClient.getInstance().getAtlasManager().getAtlasTexture(Atlases.GUI);
            if (texture == null || textureView != atlas.getGlTextureView()) {
                textureView = atlas.getGlTextureView();
                texture = TextureSetup.of(textureView, atlas.getSampler());
            }
            context.state.addSimpleElement(this);
        }

        @Override
        public void setupVertices(VertexConsumer consumer) {
            for (int i = 0; i < count; i++) {
                int g = i * 8;
                int c = i * 4;
                consumer.vertex(pose, geometry[g], geometry[g + 1]).texture(geometry[g + 4], geometry[g + 5]).color(colors[c]);
                consumer.vertex(pose, geometry[g], geometry[g + 3]).texture(geometry[g + 4], geometry[g + 7]).color(colors[c + 1]);
                consumer.vertex(pose, geometry[g + 2], geometry[g + 3]).texture(geometry[g + 6], geometry[g + 7]).color(colors[c + 2]);
                consumer.vertex(pose, geometry[g + 2], geometry[g + 1]).texture(geometry[g + 6], geometry[g + 5]).color(colors[c + 3]);
            }
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI_TEXTURED;
        }

        @Override
        public TextureSetup textureSetup() {
            return texture;
        }

        @Override
        public ScreenRect scissorArea() {
            return scissor;
        }

        @Override
        public ScreenRect bounds() {
            return visible;
        }
    }
}

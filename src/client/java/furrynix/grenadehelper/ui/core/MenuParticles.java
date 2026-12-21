package furrynix.grenadehelper.ui.core;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuTextureView;
import furrynix.grenadehelper.config.UiSettings.ParticleStyle;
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
 * Draws the floating particles behind the menu as one batched GUI element. The field, the vertex scratch arrays and
 * the render element itself are created once and reused every frame, so a frame of particles allocates nothing here;
 * sprite UVs and the atlas binding are refreshed only when the atlas texture changes (resource reload).
 */
public final class MenuParticles {
    private static final Identifier SOFT = GlassRenderer.sprite("particles/soft");
    private static final Identifier DISC = GlassRenderer.sprite("particles/disc");
    private static final Identifier PETAL = GlassRenderer.sprite("particles/petal");
    private static final Identifier SPARK = GlassRenderer.sprite("particles/spark");
    private static final int SPRITES = 4;
    /** Mouse parallax in GUI px per px of cursor offset, for the nearest particles. */
    private static final float PARALLAX = 0.012F;

    private static final ParticleField FIELD = new ParticleField();
    private static final float[] CORNERS = new float[ParticleField.CAPACITY * 8];
    private static final int[] COLORS = new int[ParticleField.CAPACITY];
    private static final byte[] SPRITE_OF = new byte[ParticleField.CAPACITY];
    private static final float[] UV = new float[SPRITES * 4];
    private static final Batch BATCH = new Batch();
    private static GpuTextureView boundView;
    private static TextureSetup textureSetup;
    private static ScreenRect bounds;

    private MenuParticles() {
    }

    /**
     * Advances and draws the particles for one frame over the whole window. Call after the backdrop scrim and before
     * the menu shell. Does nothing (and keeps the field frozen) when particles are off or motion is reduced.
     */
    public static void render(DrawContext context, ThemeTokens theme, int width, int height, float dtMs, float alpha,
                              int mouseX, int mouseY) {
        ParticleStyle style = theme.particles;
        if (alpha <= 0.01F || width <= 0 || height <= 0 || !ParticleField.visible(style, AnimClock.reduceMotion())) {
            return;
        }
        FIELD.update(style, width, height, dtMs);
        int count = FIELD.count();
        if (count == 0 || !bindAtlas()) {
            return;
        }
        float mx = Math.max(-width, Math.min(width, mouseX - width / 2F)) * PARALLAX;
        float my = Math.max(-height, Math.min(height, mouseY - height / 2F)) * PARALLAX;
        int light = style == ParticleStyle.SNOW || style == ParticleStyle.STARS ? 0xFFFFFFFF : theme.particleColor;
        float lightMix = style == ParticleStyle.SNOW ? 0.22F : style == ParticleStyle.STARS ? 0.45F : 1F;
        byte main = (byte) switch (style) {
            case SNOW, STARS -> 1;
            case PETALS -> 2;
            default -> 0;
        };
        for (int i = 0; i < count; i++) {
            float depth = FIELD.depth[i];
            float cx = FIELD.x[i] - mx * depth;
            float cy = FIELD.y[i] - my * depth;
            float half = FIELD.size[i] / 2F;
            float hx = half * FIELD.flip[i];
            float rotation = FIELD.rotation[i];
            int c = i * 8;
            if (style == ParticleStyle.PETALS && rotation != 0F) {
                float cos = (float) Math.cos(rotation);
                float sin = (float) Math.sin(rotation);
                CORNERS[c] = cx + -hx * cos - -half * sin;
                CORNERS[c + 1] = cy + -hx * sin + -half * cos;
                CORNERS[c + 2] = cx + -hx * cos - half * sin;
                CORNERS[c + 3] = cy + -hx * sin + half * cos;
                CORNERS[c + 4] = cx + hx * cos - half * sin;
                CORNERS[c + 5] = cy + hx * sin + half * cos;
                CORNERS[c + 6] = cx + hx * cos - -half * sin;
                CORNERS[c + 7] = cy + hx * sin + -half * cos;
            } else {
                CORNERS[c] = cx - hx;
                CORNERS[c + 1] = cy - half;
                CORNERS[c + 2] = cx - hx;
                CORNERS[c + 3] = cy + half;
                CORNERS[c + 4] = cx + hx;
                CORNERS[c + 5] = cy + half;
                CORNERS[c + 6] = cx + hx;
                CORNERS[c + 7] = cy - half;
            }
            int tinted = Colors.mix(theme.particleColor, theme.particleColor2, FIELD.tint[i]);
            int rgb = lightMix >= 1F ? tinted : Colors.mix(light, tinted, lightMix);
            COLORS[i] = Colors.withAlpha(rgb, Math.round(255F * Math.max(0F, Math.min(1F, FIELD.opacity[i] * alpha))));
            SPRITE_OF[i] = FIELD.variant[i] != 0 ? 3 : main;
        }
        if (bounds == null || bounds.width() != width || bounds.height() != height) {
            bounds = new ScreenRect(0, 0, width, height);
        }
        BATCH.count = count;
        BATCH.pose.set(context.getMatrices());
        BATCH.scissor = context.scissorStack.peekLast();
        context.state.addSimpleElement(BATCH);
    }

    /** Looks the atlas up again only after it was rebuilt; false while the sprites are not available. */
    private static boolean bindAtlas() {
        AbstractTexture atlas = MinecraftClient.getInstance().getAtlasManager().getAtlasTexture(Atlases.GUI);
        GpuTextureView view = atlas.getGlTextureView();
        if (view == null) {
            return false;
        }
        if (view != boundView) {
            boundView = view;
            textureSetup = TextureSetup.of(view, atlas.getSampler());
            store(0, GuiQuads.sprite(SOFT));
            store(1, GuiQuads.sprite(DISC));
            store(2, GuiQuads.sprite(PETAL));
            store(3, GuiQuads.sprite(SPARK));
        }
        return true;
    }

    private static void store(int index, Sprite sprite) {
        UV[index * 4] = sprite.getMinU();
        UV[index * 4 + 1] = sprite.getMinV();
        UV[index * 4 + 2] = sprite.getMaxU();
        UV[index * 4 + 3] = sprite.getMaxV();
    }

    /** The single reusable render element; vanilla reads it later in the same frame. */
    private static final class Batch implements SimpleGuiElementRenderState {
        final Matrix3x2f pose = new Matrix3x2f();
        ScreenRect scissor;
        int count;

        @Override
        public void setupVertices(VertexConsumer consumer) {
            for (int i = 0; i < count; i++) {
                int c = i * 8;
                int uv = SPRITE_OF[i] * 4;
                int color = COLORS[i];
                consumer.vertex(pose, CORNERS[c], CORNERS[c + 1]).texture(UV[uv], UV[uv + 1]).color(color);
                consumer.vertex(pose, CORNERS[c + 2], CORNERS[c + 3]).texture(UV[uv], UV[uv + 3]).color(color);
                consumer.vertex(pose, CORNERS[c + 4], CORNERS[c + 5]).texture(UV[uv + 2], UV[uv + 3]).color(color);
                consumer.vertex(pose, CORNERS[c + 6], CORNERS[c + 7]).texture(UV[uv + 2], UV[uv + 1]).color(color);
            }
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI_TEXTURED;
        }

        @Override
        public TextureSetup textureSetup() {
            return textureSetup;
        }

        @Override
        public ScreenRect scissorArea() {
            return scissor;
        }

        @Override
        public ScreenRect bounds() {
            return bounds;
        }
    }
}

package furrynix.grenadehelper.ui.core;

import com.mojang.blaze3d.pipeline.RenderPipeline;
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

import java.util.Arrays;

/**
 * Batches axis-aligned quads with per-corner colours into one vanilla GUI render element (same path as
 * {@code DrawContext.drawGuiTexture}), so gradients and procedural backgrounds cost one batch and no texture uploads.
 */
public final class GuiQuads {
    private final boolean textured;
    private float[] geometry = new float[8 * 16];
    private int[] colors = new int[4 * 16];
    private int count;

    private GuiQuads(boolean textured) {
        this.textured = textured;
    }

    /** Quads sampling the GUI sprite atlas (pipeline {@code GUI_TEXTURED}). */
    public static GuiQuads textured() {
        return new GuiQuads(true);
    }

    /** Untextured colour quads (pipeline {@code GUI}). */
    public static GuiQuads colored() {
        return new GuiQuads(false);
    }

    public int size() {
        return count;
    }

    /** Empties the batch so one instance can be refilled every frame; submitted batches keep their own copy. */
    public GuiQuads clear() {
        count = 0;
        return this;
    }

    /** Corner colours: top-left, bottom-left, bottom-right, top-right. */
    public GuiQuads add(float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int tl, int bl, int br, int tr) {
        if (x2 <= x1 || y2 <= y1) {
            return this;
        }
        if ((count + 1) * 8 > geometry.length) {
            geometry = Arrays.copyOf(geometry, geometry.length * 2);
            colors = Arrays.copyOf(colors, colors.length * 2);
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
        return this;
    }

    public GuiQuads add(float x1, float y1, float x2, float y2, int color) {
        return add(x1, y1, x2, y2, 0F, 0F, 0F, 0F, color, color, color, color);
    }

    /** Submits the batch to the context's current layer with its current pose and scissor. */
    public void submit(DrawContext context) {
        if (count == 0) {
            return;
        }
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            int g = i * 8;
            minX = Math.min(minX, geometry[g]);
            minY = Math.min(minY, geometry[g + 1]);
            maxX = Math.max(maxX, geometry[g + 2]);
            maxY = Math.max(maxY, geometry[g + 3]);
        }
        Matrix3x2f pose = new Matrix3x2f(context.getMatrices());
        ScreenRect scissor = context.scissorStack.peekLast();
        int bx = (int) Math.floor(minX);
        int by = (int) Math.floor(minY);
        ScreenRect bounds = new ScreenRect(bx, by, (int) Math.ceil(maxX) - bx, (int) Math.ceil(maxY) - by).transformEachVertex(pose);
        if (scissor != null) {
            bounds = scissor.intersection(bounds);
            if (bounds == null) {
                return;
            }
        }
        RenderPipeline pipeline = textured ? RenderPipelines.GUI_TEXTURED : RenderPipelines.GUI;
        TextureSetup setup = textured ? atlasTexture() : TextureSetup.empty();
        context.state.addSimpleElement(new Batch(pipeline, setup, pose, Arrays.copyOf(geometry, count * 8),
                Arrays.copyOf(colors, count * 4), count, textured, scissor, bounds));
    }

    public static Sprite sprite(Identifier id) {
        return MinecraftClient.getInstance().getAtlasManager().getAtlasTexture(Atlases.GUI).getSprite(id);
    }

    private static TextureSetup atlasTexture() {
        AbstractTexture texture = MinecraftClient.getInstance().getAtlasManager().getAtlasTexture(Atlases.GUI);
        return TextureSetup.of(texture.getGlTextureView(), texture.getSampler());
    }

    private record Batch(RenderPipeline pipeline, TextureSetup textureSetup, Matrix3x2f pose, float[] geometry, int[] colors,
                         int count, boolean textured, ScreenRect scissorArea, ScreenRect bounds) implements SimpleGuiElementRenderState {
        @Override
        public void setupVertices(VertexConsumer consumer) {
            for (int i = 0; i < count; i++) {
                int g = i * 8;
                int c = i * 4;
                vertex(consumer, geometry[g], geometry[g + 1], geometry[g + 4], geometry[g + 5], colors[c]);
                vertex(consumer, geometry[g], geometry[g + 3], geometry[g + 4], geometry[g + 7], colors[c + 1]);
                vertex(consumer, geometry[g + 2], geometry[g + 3], geometry[g + 6], geometry[g + 7], colors[c + 2]);
                vertex(consumer, geometry[g + 2], geometry[g + 1], geometry[g + 6], geometry[g + 5], colors[c + 3]);
            }
        }

        private void vertex(VertexConsumer consumer, float x, float y, float u, float v, int color) {
            VertexConsumer vertex = consumer.vertex(pose, x, y);
            if (textured) {
                vertex = vertex.texture(u, v);
            }
            vertex.color(color);
        }
    }
}

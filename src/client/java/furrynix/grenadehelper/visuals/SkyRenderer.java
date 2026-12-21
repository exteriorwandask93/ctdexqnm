package furrynix.grenadehelper.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.MappableRingBuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Draws the custom skies on Minecraft's own sky pass: one full-screen triangle whose fragment shader paints the sky
 * for the view direction of every pixel, so the result is a real sky around the player rather than a flat backdrop.
 * It replaces the vanilla sky disc, sunrise glow, sun, moon and stars for that frame and blends into the frame's fog
 * colour at the horizon exactly where the vanilla disc would.
 */
public final class SkyRenderer {
    private static final Identifier SHADER = Identifier.of(FurrynixClient.MOD_ID, "core/custom_sky");
    private static final int UBO_SIZE = new Std140SizeCalculator().putVec4().putVec4().get();
    private static final SkyClock CLOCK = new SkyClock();
    private static final Vector4f WHITE = new Vector4f(1F, 1F, 1F, 1F);
    private static final Vector3f NO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static RenderPipeline pipeline;
    private static MappableRingBuffer uniforms;
    private static boolean verified;

    private SkyRenderer() {
    }

    /** Animation timeline shared by every sky; exposed so the menu can show whether motion is running. */
    public static SkyClock clock() {
        return CLOCK;
    }

    /** Draws {@code style} into the main framebuffer. Returns false if the GPU rejected the sky pipeline. */
    public static boolean render(SkyStyle style) {
        try {
            if (!prepare()) {
                return false;
            }
            var visuals = UiRuntime.settings().visuals;
            CLOCK.frame(AnimClock.reduceMotion(), visuals.skySpeed);
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            GpuBuffer block = uniforms.getBlocking();
            try (GpuBuffer.MappedView view = encoder.mapBuffer(block, false, true)) {
                ByteBuffer data = view.data().order(java.nio.ByteOrder.nativeOrder());
                // std140: vec4 Params at 0, vec4 Horizon at 16.
                data.putFloat(0, CLOCK.seconds()).putFloat(4, style.shaderId())
                        .putFloat(8, (float) Math.toRadians(visuals.skyRotation)).putFloat(12, visuals.skyBrightness / 100F);
                data.putFloat(16, style.horizonRed()).putFloat(20, style.horizonGreen())
                        .putFloat(24, style.horizonBlue()).putFloat(28, visuals.panoramic ? 1F : 0F);
            }
            GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                    .write(RenderSystem.getModelViewMatrix(), WHITE, NO_OFFSET, IDENTITY);
            GpuTextureView color = MinecraftClient.getInstance().getFramebuffer().getColorAttachmentView();
            GpuTextureView depth = MinecraftClient.getInstance().getFramebuffer().getDepthAttachmentView();
            try (RenderPass pass = encoder.createRenderPass(() -> "Furrynix Client sky", color, OptionalInt.empty(), depth,
                    OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.setUniform("GhSky", block);
                var image = style == SkyStyle.IMAGE ? SkyImages.texture()
                        : MinecraftClient.getInstance().getTextureManager().getTexture(MissingSprite.getMissingSpriteId());
                pass.bindTexture("SkyImage", image.getGlTextureView(), RenderSystem.getSamplerCache().get(
                        AddressMode.REPEAT, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false));
                pass.draw(0, 3);
            }
            uniforms.rotate();
            return true;
        } catch (RuntimeException failure) {
            WorldVisuals.markSkyUnavailable();
            return false;
        }
    }

    private static boolean prepare() {
        if (pipeline == null) {
            pipeline = RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
                    .withLocation(Identifier.of(FurrynixClient.MOD_ID, "pipeline/custom_sky"))
                    .withVertexShader(SHADER)
                    .withFragmentShader(SHADER)
                    .withSampler("SkyImage")
                    .withUniform("GhSky", UniformType.UNIFORM_BUFFER)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build();
            uniforms = new MappableRingBuffer(() -> "Furrynix Client sky UBO", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE,
                    UBO_SIZE);
        }
        if (!verified) {
            verified = true;
            if (!RenderSystem.getDevice().precompilePipeline(pipeline).isValid()) {
                WorldVisuals.markSkyUnavailable();
                return false;
            }
        }
        return true;
    }
}

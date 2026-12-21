package furrynix.grenadehelper.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalInt;
import java.util.function.Supplier;

/**
 * World colour grading: one full-screen pass over the main framebuffer right after the world, the entities and the
 * first-person hand have been drawn and before any HUD or screen element is, so saturation, contrast and shadow depth
 * reach terrain, sky and models alike while crosshair, hotbar, overlays and menus keep their exact colours.
 * <p>
 * Per frame the pass costs one texture copy and one triangle. Uniforms are uploaded only when the settings change and
 * the scratch texture is reallocated only on a resize, so a steady frame allocates nothing here. Every failure is
 * logged once and switches the pass off for the session instead of failing silently.
 */
public final class WorldGradePass {
    private static final Logger LOGGER = LoggerFactory.getLogger("Furrynix Client/Visuals");
    private static final int UBO_SIZE = 48;
    private static final Supplier<String> PASS_LABEL = () -> "Furrynix Client world grade";
    private static final Supplier<String> UBO_LABEL = () -> "Furrynix Client world grade UBO";
    private static final ByteBuffer STAGING = ByteBuffer.allocateDirect(UBO_SIZE).order(ByteOrder.nativeOrder());
    private static final float[] TINT = new float[3];

    private static RenderPipeline pipeline;
    private static GpuBuffer uniforms;
    private static GpuTexture scratch;
    private static GpuTextureView scratchView;
    private static int uploadedRevision = Integer.MIN_VALUE;
    private static boolean announced;

    private WorldGradePass() {
    }

    /** Render thread, once per frame after the world pass. */
    public static void apply(Framebuffer target) {
        if (!WorldVisuals.gradeActive()) {
            return;
        }
        GpuTexture color = target.getColorAttachment();
        GpuTextureView colorView = target.getColorAttachmentView();
        if (color == null || colorView == null) {
            return;
        }
        try {
            GpuDevice device = RenderSystem.getDevice();
            if (!prepare(device, color)) {
                return;
            }
            CommandEncoder encoder = device.createCommandEncoder();
            uploadUniforms(encoder);
            int width = color.getWidth(0);
            int height = color.getHeight(0);
            encoder.copyTextureToTexture(color, scratch, 0, 0, 0, 0, 0, width, height);
            try (RenderPass pass = encoder.createRenderPass(PASS_LABEL, colorView, OptionalInt.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("GhGrade", uniforms);
                pass.bindTexture("InSampler", scratchView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                pass.draw(0, 3);
            }
            if (!announced) {
                announced = true;
                LOGGER.info("World colour grading is active ({}x{}, before the HUD)", width, height);
            }
        } catch (RuntimeException failure) {
            LOGGER.error("World colour grading failed and is switched off for this session", failure);
            WorldVisuals.markGradeUnavailable();
        }
    }

    private static boolean prepare(GpuDevice device, GpuTexture color) {
        if (pipeline == null) {
            RenderPipeline candidate = RenderPipeline.builder()
                    .withLocation(Identifier.of(FurrynixClient.MOD_ID, "pipeline/world_grade"))
                    .withVertexShader("core/screenquad")
                    .withFragmentShader(Identifier.of(FurrynixClient.MOD_ID, "core/world_grade"))
                    .withUniform("GhGrade", UniformType.UNIFORM_BUFFER)
                    .withSampler("InSampler")
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .build();
            if (!device.precompilePipeline(candidate).isValid()) {
                LOGGER.error("World colour grading is unavailable: shader furrynixclient:core/world_grade did not compile"
                        + " or link on this GPU (see the shader log above)");
                WorldVisuals.markGradeUnavailable();
                return false;
            }
            uniforms = device.createBuffer(UBO_LABEL, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
            uploadedRevision = Integer.MIN_VALUE;
            pipeline = candidate;
        }
        int width = color.getWidth(0);
        int height = color.getHeight(0);
        if (scratch == null || scratch.getWidth(0) != width || scratch.getHeight(0) != height) {
            if (scratch != null) {
                scratchView.close();
                scratch.close();
            }
            scratch = device.createTexture("Furrynix Client world grade source",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, width, height, 1, 1);
            scratchView = device.createTextureView(scratch);
        }
        return true;
    }

    /** std140: vec4 Tone (contrast power, shadow strength, knee, minimum ratio), vec4 Color (saturation, vibrance, edge carry), vec4 Tint. */
    private static void uploadUniforms(CommandEncoder encoder) {
        int revision = UiRuntime.revision();
        if (revision == uploadedRevision) {
            return;
        }
        LightingMath.normalizedTint(WorldVisuals.tintRgb(), TINT);
        STAGING.clear();
        STAGING.putFloat(0, GradeMath.contrastPower(WorldVisuals.contrast()))
                .putFloat(4, GradeMath.shadowStrength(WorldVisuals.shadowDepth()))
                .putFloat(8, GradeMath.SHADOW_KNEE)
                .putFloat(12, GradeMath.MIN_RATIO);
        STAGING.putFloat(16, GradeMath.saturation(WorldVisuals.saturation()))
                .putFloat(20, GradeMath.VIBRANCE)
                .putFloat(24, GradeMath.EDGE_CARRY)
                .putFloat(28, 0F);
        STAGING.putFloat(32, TINT[0]).putFloat(36, TINT[1]).putFloat(40, TINT[2]).putFloat(44, WorldVisuals.tintStrength());
        encoder.writeToBuffer(uniforms.slice(), STAGING);
        uploadedRevision = revision;
    }
}

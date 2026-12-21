package furrynix.grenadehelper.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.OptionalInt;

/** Redirect just the first-person models into transparent colour, retaining vanilla's hand depth. */
public final class HandOutline {
    private static final Logger LOGGER = LoggerFactory.getLogger("Furrynix Client/Visuals");
    private static final int UBO_SIZE = 48;
    private static final ByteBuffer STAGING = ByteBuffer.allocateDirect(UBO_SIZE).order(ByteOrder.nativeOrder());
    private static RenderPipeline horizontal;
    private static RenderPipeline composite;
    private static GpuBuffer uniforms;
    private static Framebuffer hand;
    private static Framebuffer mask;
    private static int uploadedRevision = Integer.MIN_VALUE;
    private static boolean unavailable;
    private static boolean announced;

    private HandOutline() {
    }

    static boolean allowed(UiSettings.Outline settings, boolean localFirstPerson, boolean hidden,
                           boolean spectator, boolean shaderPack, boolean nested) {
        return settings.enabled && settings.opacity > 0 && localFirstPerson && !hidden && !spectator && !shaderPack && !nested;
    }

    static boolean eligible(MinecraftClient client) {
        UiSettings.Outline settings = UiRuntime.settings().visuals.outline;
        if (!settings.enabled || unavailable || client.player == null || client.interactionManager == null) {
            return false;
        }
        // Invisibility hides vanilla skin, not a resource-pack item or a passenger.
        var camera = client.gameRenderer.getCamera();
        return allowed(settings, client.options.getPerspective().isFirstPerson() && !camera.isThirdPerson()
                        && camera.getFocusedEntity() == client.player && !client.gameRenderer.isRenderingPanorama(),
                client.options.hudHidden || client.player.isSleeping(),
                client.interactionManager.getCurrentGameMode() == GameMode.SPECTATOR, ShaderCompat.shaderPackActive(),
                RenderSystem.outputColorTextureOverride != null || RenderSystem.outputDepthTextureOverride != null);
    }

    public static void renderViewmodels(MinecraftClient client, List<EntityRenderState> models, CameraRenderState camera,
                                        MatrixStack matrices, OrderedRenderCommandQueue queue) {
        // Finish ordinary entities before redirecting either attachment.
        flush(client);
        boolean capture = begin(client, true);
        try {
            Vec3d eye = camera.pos;
            for (int i = 0; i < models.size(); i++) {
                EntityRenderState model = models.get(i);
                client.getEntityRenderDispatcher().render(model, camera, model.x - eye.x, model.y - eye.y,
                        model.z - eye.z, matrices, queue);
            }
        } finally {
            if (capture) {
                finish(client);
            }
        }
    }

    private static void flush(MinecraftClient client) {
        client.gameRenderer.getEntityRenderDispatcher().render();
        client.getBufferBuilders().getEntityVertexConsumers().draw();
        client.getBufferBuilders().getEffectVertexConsumers().draw();
    }

    public static boolean begin(MinecraftClient client, boolean worldModel) {
        UiSettings.Outline settings = UiRuntime.settings().visuals.outline;
        if (!eligible(client)) {
            if (uniforms != null && (!settings.enabled || settings.opacity == 0 || ShaderCompat.shaderPackActive())) {
                close();
            }
            return false;
        }

        Framebuffer main = client.getFramebuffer();
        GpuTextureView target = main.getColorAttachmentView();
        GpuTextureView depth = main.getDepthAttachmentView();
        if (target == null || depth == null || main.textureWidth <= 0 || main.textureHeight <= 0) {
            return false;
        }
        try {
            GpuDevice device = RenderSystem.getDevice();
            CommandEncoder encoder = device.createCommandEncoder();
            prepare(device, main.textureWidth, main.textureHeight);
            upload(encoder, settings);
            // Vanilla clears depth just before the hand; world models instead need the pre-existing scene depth.
            if (worldModel) {
                hand.copyDepthFrom(main);
                encoder.clearColorTexture(hand.getColorAttachment(), 0);
            } else {
                encoder.clearColorAndDepthTextures(hand.getColorAttachment(), 0, hand.getDepthAttachment(), 1.0);
            }
        } catch (RuntimeException failure) {
            disable(failure);
            return false;
        }

        RenderSystem.outputColorTextureOverride = hand.getColorAttachmentView();
        RenderSystem.outputDepthTextureOverride = depth;
        return true;
    }

    public static void finish(MinecraftClient client) {
        try {
            // Vanilla drains the held-item queue itself. Include any remaining modded layers before compositing.
            flush(client);
        } finally {
            RenderSystem.outputColorTextureOverride = null;
            RenderSystem.outputDepthTextureOverride = null;
        }
        Framebuffer main = client.getFramebuffer();
        GpuTextureView target = main.getColorAttachmentView();
        try {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            try (RenderPass pass = encoder.createRenderPass(() -> "Furrynix Client hand mask",
                    mask.getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(horizontal);
                var nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
                pass.bindTexture("BeforeDepth", hand.getDepthAttachmentView(), nearest);
                pass.bindTexture("AfterDepth", main.getDepthAttachmentView(), nearest);
                pass.setUniform("GhOutline", uniforms);
                pass.bindTexture("HandSampler", hand.getColorAttachmentView(), RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
                pass.draw(0, 3);
            }
            try (RenderPass pass = encoder.createRenderPass(() -> "Furrynix Client hand outline", target, OptionalInt.empty())) {
                pass.setPipeline(composite);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("GhOutline", uniforms);
                pass.bindTexture("HandSampler", hand.getColorAttachmentView(), RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                pass.bindTexture("MaskSampler", mask.getColorAttachmentView(), RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
                pass.draw(0, 3);
            }
            if (!announced) {
                announced = true;
                LOGGER.info("First-person outline active ({}x{})", main.textureWidth, main.textureHeight);
            }
        } catch (RuntimeException failure) {
            try {
                hand.drawBlit(target);
            } finally {
                disable(failure);
            }
        }
    }

    private static RenderPipeline pipeline(boolean first) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Identifier.of(FurrynixClient.MOD_ID, first ? "pipeline/hand_mask" : "pipeline/hand_outline"))
                .withVertexShader("core/screenquad")
                .withFragmentShader(Identifier.of(FurrynixClient.MOD_ID, "core/hand_outline"))
                .withUniform("GhOutline", UniformType.UNIFORM_BUFFER)
                .withSampler("HandSampler")
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false);
        if (first) {
            builder.withShaderDefine("GH_HORIZONTAL").withSampler("BeforeDepth").withSampler("AfterDepth");
        } else {
            builder.withSampler("MaskSampler").withUniform("Globals", UniformType.UNIFORM_BUFFER)
                    .withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA);
        }
        return builder.build();
    }

    private static void prepare(GpuDevice device, int width, int height) {
        if (horizontal == null) {
            horizontal = pipeline(true);
            composite = pipeline(false);
        }
        if (uniforms == null) {
            if (!device.precompilePipeline(horizontal).isValid() || !device.precompilePipeline(composite).isValid()) {
                throw new IllegalStateException("Could not compile furrynixclient:core/hand_outline");
            }
            uniforms = device.createBuffer(() -> "Furrynix Client outline UBO",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
        }
        if (hand == null) {
            hand = new SimpleFramebuffer("Furrynix Client hand", width, height, true);
            mask = new SimpleFramebuffer("Furrynix Client hand mask", width, height, false);
        } else if (hand.textureWidth != width || hand.textureHeight != height) {
            hand.resize(width, height);
            mask.resize(width, height);
        }
    }

    private static void upload(CommandEncoder encoder, UiSettings.Outline settings) {
        int revision = UiRuntime.revision();
        if (revision != uploadedRevision) {
            ThemeTokens theme = ThemeTokens.current();
            writeUniforms(STAGING, settings, theme.accent, theme.accent2, AnimClock.reduceMotion());
            encoder.writeToBuffer(uniforms.slice(), STAGING);
            uploadedRevision = revision;
        }
    }

    static void writeUniforms(ByteBuffer data, UiSettings.Outline settings, int accent, int secondary, boolean reduceMotion) {
        int color = settings.colorMode == UiSettings.EffectColor.CUSTOM ? UiSettings.parseColor(settings.color, accent) : accent;
        boolean gradient = settings.colorMode == UiSettings.EffectColor.GRADIENT;
        // Monochrome themes deliberately use the same accent at both stops.
        if (gradient && accent == secondary) {
            secondary = Colors.mix(accent, Colors.relativeLuminance(accent) > 0.4 ? 0xFF000000 : 0xFFFFFFFF, 0.5);
        }
        float glow = settings.glow / 100F * (settings.style == UiSettings.OutlineStyle.NEON ? 1.65F : 0.45F);
        data.clear();
        putRgb(data, color);
        data.putFloat(settings.opacity / 100F);
        putRgb(data, gradient ? secondary : color);
        data.putFloat(gradient && !reduceMotion ? 240F : 0F);
        data.putFloat(settings.thickness).putFloat(glow)
                .putFloat(settings.style == UiSettings.OutlineStyle.FILL ? 0.16F : 0F).putFloat(0F);
        data.flip();
    }

    private static void putRgb(ByteBuffer data, int color) {
        data.putFloat((color >> 16 & 255) / 255F).putFloat((color >> 8 & 255) / 255F).putFloat((color & 255) / 255F);
    }

    private static void disable(RuntimeException failure) {
        unavailable = true;
        LOGGER.error("First-person outline disabled for this session", failure);
        close();
    }

    public static void close() {
        if (hand != null) {
            hand.delete();
            hand = null;
        }
        if (mask != null) {
            mask.delete();
            mask = null;
        }
        if (uniforms != null) {
            uniforms.close();
            uniforms = null;
            uploadedRevision = Integer.MIN_VALUE;
        }
    }
}

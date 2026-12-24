package furrynix.grenadehelper.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalInt;

public final class MotionBlur {
    private static final ByteBuffer PARAMS = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());
    private static RenderPipeline pipeline;
    private static GpuBuffer uniform;
    private static GpuTexture history;
    private static GpuTextureView view;
    private static final History frames = new History();
    private static boolean failed;
    private static boolean active;

    private MotionBlur() {}

    // History weight, not the incoming frame's weight. Exponential decay composes across frame rates.
    static float weight(int percent, double seconds) {
        if (percent <= 0 || seconds <= 0 || !Double.isFinite(seconds)) return 0;
        double retention = 0.75 * Math.min(percent, 100) / 100.0;
        return (float) Math.min(0.95, Math.pow(retention, seconds * 60));
    }

    static final class History {
        private Object world;
        private int width, height;
        private long last;
        private boolean drawn;

        void begin(boolean enabled, Object currentWorld) {
            if (!enabled || !drawn || currentWorld != world) last = 0;
            world = enabled ? currentWorld : null;
            drawn = false;
        }

        float next(int w, int h, long now, int strength) {
            long delta = now - last;
            boolean reset = last == 0 || world == null || width != w || height != h || delta > 250_000_000L;
            last = now;
            width = w;
            height = h;
            drawn = true;
            return reset ? 0 : weight(strength, delta / 1e9);
        }
    }

    public static void beginFrame(MinecraftClient client) {
        active = !failed && UiRuntime.settings().visuals.motionBlurEnabled && client.world != null
                && client.getOverlay() == null && (client.currentScreen == null || client.currentScreen instanceof ChatScreen);
        frames.begin(active, client.world);
        if (!active && history != null) releaseHistory();
    }

    public static void apply(MinecraftClient client) {
        if (!active) return;
        var target = client.getFramebuffer();
        var color = target.getColorAttachment();
        var output = target.getColorAttachmentView();
        if (color == null || output == null) return;
        try {
            int w = color.getWidth(0), h = color.getHeight(0);
            if (w <= 0 || h <= 0) return;
            GpuDevice device = RenderSystem.getDevice();
            if (pipeline == null) prepare(device);
            float weight = frames.next(w, h, System.nanoTime(), UiRuntime.settings().visuals.motionBlurStrength);
            if (history == null || history.getWidth(0) != w || history.getHeight(0) != h || history.getFormat() != color.getFormat()) {
                releaseHistory();
                history = device.createTexture("Furrynix motion history", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                        color.getFormat(), w, h, 1, 1);
                view = device.createTextureView(history);
                weight = 0;
            }
            var encoder = device.createCommandEncoder();
            if (weight > 0) {
                PARAMS.clear().putFloat(0, weight);
                encoder.writeToBuffer(uniform.slice(), PARAMS);
                // The destination already contains the current frame. Blend history over it without sampling the target.
                try (var pass = encoder.createRenderPass(() -> "Furrynix motion blur", output, OptionalInt.empty())) {
                    pass.setPipeline(pipeline);
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setUniform("BlurParams", uniform);
                    pass.bindTexture("History", view, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                    pass.draw(0, 3);
                }
            }
            encoder.copyTextureToTexture(color, history, 0, 0, 0, 0, 0, w, h);
        } catch (RuntimeException failure) {
            failed = true;
            LoggerFactory.getLogger("Furrynix Client/Visuals").warn("Motion blur disabled for this session", failure);
            close();
        }
    }

    private static void prepare(GpuDevice device) {
        var candidate = RenderPipeline.builder()
                .withLocation(Identifier.of(FurrynixClient.MOD_ID, "pipeline/motion_blur"))
                .withVertexShader("core/screenquad")
                .withFragmentShader(Identifier.of(FurrynixClient.MOD_ID, "core/motion_blur"))
                .withSampler("History")
                .withUniform("BlurParams", UniformType.UNIFORM_BUFFER)
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                .withDepthWrite(false)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withBlend(new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA,
                        SourceFactor.ZERO, DestFactor.ONE))
                .build();
        if (!device.precompilePipeline(candidate).isValid()) throw new IllegalStateException("Invalid motion blur shader");
        uniform = device.createBuffer(() -> "Furrynix blur params", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
        pipeline = candidate;
    }

    private static void releaseHistory() {
        if (view != null) view.close();
        if (history != null) history.close();
        view = null;
        history = null;
    }

    public static void close() {
        active = false;
        frames.begin(false, null);
        releaseHistory();
        if (uniform != null) uniform.close();
        uniform = null;
        pipeline = null;
    }
}

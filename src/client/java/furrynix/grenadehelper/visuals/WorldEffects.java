package furrynix.grenadehelper.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Render-thread only. Both effects share one depth-tested, full-bright, non-depth-writing sprite batch. */
public final class WorldEffects {
    private static final JumpCircle[] RINGS = {new JumpCircle(), new JumpCircle(), new JumpCircle(), new JumpCircle()};
    private static final WorldParticles PARTICLES = new WorldParticles();
    private static final Tint RING_TINT = new Tint();
    private static final Tint PARTICLE_TINT = new Tint();
    private static final Vector3f POSITION = new Vector3f();
    private static ClientPlayerEntity owner;
    private static World world;
    private static int nextRing;
    private static double lastMs;

    private WorldEffects() {
    }

    public static void reset() {
        if (owner == null) {
            return;
        }
        for (JumpCircle ring : RINGS) {
            ring.clear();
        }
        PARTICLES.clear();
        nextRing = 0;
        owner = null;
        world = null;
    }

    private static void bind(ClientPlayerEntity player) {
        if (owner != player || world != player.getEntityWorld()) {
            reset();
            owner = player;
            world = player.getEntityWorld();
            lastMs = player.age * 50.0;
        }
    }

    public static void onJump(ClientPlayerEntity player) {
        if (UiRuntime.settings().visuals.jump.enabled) {
            bind(player);
            RINGS[nextRing].start(player.getX(), player.getY(), player.getZ(), player.age * 50.0);
            nextRing = (nextRing + 1) % RINGS.length;
        }
    }

    public static void render(WorldRenderContext context) {
        UiSettings.Visuals visuals = UiRuntime.settings().visuals;
        UiSettings.Jump jump = visuals.jump;
        UiSettings.Particles particles = visuals.particles;
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if ((!jump.enabled && !particles.enabled) || player == null || client.world == null) {
            if (owner != null) {
                reset();
            }
            return;
        }
        bind(player);
        // Interpolated game time freezes during pause; keep the tick count in double for long sessions.
        float tick = client.getRenderTickCounter().getTickProgress(false);
        double nowMs = (player.age + (double) tick) * 50.0;
        float seconds = (float) Math.clamp(nowMs - lastMs, 0.0, AnimClock.MAX_DT_MS) * 0.001F;
        lastMs = nowMs;
        boolean reduce = AnimClock.reduceMotion();
        PARTICLES.update(particles,
                MathHelper.lerp(tick, player.lastX, player.getX()),
                MathHelper.lerp(tick, player.lastY, player.getY()),
                MathHelper.lerp(tick, player.lastZ, player.getZ()), seconds, reduce);
        boolean visible = PARTICLES.count > 0;
        for (JumpCircle ring : RINGS) {
            visible |= ring.update(jump, nowMs, reduce);
        }
        if (!visible || context.consumers() == null) {
            return;
        }

        Camera camera = context.gameRenderer().getCamera();
        Matrix4f matrix = context.matrices().peek().getPositionMatrix();
        VertexConsumer buffer = context.consumers().getBuffer(Atlas.LAYER);
        drawRings(buffer, matrix, camera.getCameraPos(), jump);
        if (PARTICLES.count > 0) {
            drawParticles(buffer, matrix, camera, particles);
        }
        if (context.consumers() instanceof VertexConsumerProvider.Immediate immediate) {
            immediate.draw(Atlas.LAYER);
        }
    }

    private static void drawRings(VertexConsumer buffer, Matrix4f matrix, Vec3d camera, UiSettings.Jump settings) {
        float u = settings.style == UiSettings.JumpStyle.NEON ? 0.5F : 0F;
        float v = settings.style == UiSettings.JumpStyle.DOUBLE ? 0.5F : 0F;
        for (JumpCircle ring : RINGS) {
            if (ring.alpha <= 0F || ring.radius <= 0F) {
                continue;
            }
            int color = Colors.pct(RING_TINT.resolve(settings), settings.opacity * ring.alpha);
            float half = ring.radius / 0.82F; // The outer 18% of each ring tile is glow.
            float z = camera.y < ring.y ? -half : half;
            quad(buffer, matrix, (float) (ring.x - camera.x), (float) (ring.y - camera.y), (float) (ring.z - camera.z),
                    -half, 0F, -z, -half, 0F, z, u, v, 0.5F, color);
        }
    }

    private static void drawParticles(VertexConsumer buffer, Matrix4f matrix, Camera camera, UiSettings.Particles settings) {
        Vec3d eye = camera.getCameraPos();
        Vector3fc left = camera.getDiagonalPlane();
        Vector3fc up = camera.getVerticalPlane();
        float half = settings.size * 0.005F;
        float ax = (left.x() + up.x()) * half, ay = (left.y() + up.y()) * half, az = (left.z() + up.z()) * half;
        float bx = (left.x() - up.x()) * half, by = (left.y() - up.y()) * half, bz = (left.z() - up.z()) * half;
        int tint = PARTICLE_TINT.resolve(settings);
        for (int i = 0; i < PARTICLES.count; i++) {
            WorldParticles.Particle p = PARTICLES.slots[i];
            int shape = settings.shape == UiSettings.Shape.MIX ? p.shape : settings.shape.ordinal();
            int rgb = settings.colorMode == UiSettings.EffectColor.RAINBOW ? p.rainbow : tint;
            int color = Colors.pct(rgb, settings.opacity * p.alpha);
            quad(buffer, matrix, (float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z),
                    ax, ay, az, bx, by, bz, 0.5F + (shape % 4) * 0.125F, 0.5F + (shape / 4) * 0.125F, 0.125F, color);
        }
    }

    // The two left corners and their opposites give a camera-facing or horizontal quad without matrix pushes.
    private static void quad(VertexConsumer buffer, Matrix4f matrix, float x, float y, float z,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float u, float v, float size, int color) {
        if (Colors.alpha(color) == 0) {
            return;
        }
        vertex(buffer, matrix, x + ax, y + ay, z + az, u, v, color);
        vertex(buffer, matrix, x + bx, y + by, z + bz, u, v + size, color);
        vertex(buffer, matrix, x - ax, y - ay, z - az, u + size, v + size, color);
        vertex(buffer, matrix, x - bx, y - by, z - bz, u + size, v, color);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, float x, float y, float z,
                               float u, float v, int color) {
        matrix.transformPosition(x, y, z, POSITION);
        buffer.vertex(POSITION.x, POSITION.y, POSITION.z, color, u, v, OverlayTexture.DEFAULT_UV,
                LightmapTextureManager.MAX_LIGHT_COORDINATE, 0F, 1F, 0F);
    }

    private static final class Atlas {
        private static final Identifier TEXTURE = Identifier.of(FurrynixClient.MOD_ID, "textures/visuals/world_effects.png");
        // ENTITY_EYES blends without an alpha cutoff. Skip vanilla's allocating translucent quad sort.
        private static final RenderLayer LAYER = RenderLayer.of("furrynixclient_world_effects",
                RenderSetup.builder(RenderPipelines.ENTITY_EYES)
                        .texture("Sampler0", TEXTURE, () -> RenderSystem.getSamplerCache().get(FilterMode.LINEAR))
                        .build());
    }

    private static final class Tint {
        private String hex;
        private int custom;

        int resolve(UiSettings.Effect settings) {
            if (settings.colorMode != UiSettings.EffectColor.CUSTOM) {
                return ThemeTokens.current().accent;
            }
            if (!settings.color.equals(hex)) {
                hex = settings.color;
                custom = UiSettings.parseColor(hex, 0xFFFFFFFF);
            }
            return custom;
        }
    }
}

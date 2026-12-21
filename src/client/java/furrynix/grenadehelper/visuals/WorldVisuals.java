package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Vector4f;

/**
 * What the world-visual hooks ask at runtime. Every answer comes from the player's {@code visuals} settings and is
 * purely client-side: nothing here is sent to the server or changes game logic. While an Iris shader pack renders the
 * world, the custom sky, the colour grading and the model shading step aside so the pack keeps full control; Iris
 * without an active pack, and Sodium, change nothing here.
 */
public final class WorldVisuals {
    private static volatile boolean skyUnavailable;
    private static volatile boolean gradeUnavailable;
    private static volatile float skyLightFactor = 1F;

    private WorldVisuals() {
    }

    private static UiSettings.Visuals settings() {
        return UiRuntime.settings().visuals;
    }

    /** Sky, time, weather and fog overrides share one switch. */
    private static boolean atmosphereOn(UiSettings.Visuals visuals) {
        return visuals != null && !Boolean.FALSE.equals(visuals.atmosphere);
    }

    /** The custom sky to draw this frame, or null when the vanilla / server sky should render. */
    public static SkyStyle activeSky() {
        UiSettings.Visuals visuals = settings();
        if (!atmosphereOn(visuals) || visuals.sky == null || visuals.sky == UiSettings.SkyPreset.SERVER
                || (visuals.sky == UiSettings.SkyPreset.IMAGE && SkyImages.texture() == null)
                || skyUnavailable || ShaderCompat.shaderPackActive()) {
            return null;
        }
        return SkyStyle.of(visuals.sky);
    }

    /** Called when the sky pipeline cannot be used on this GPU; the vanilla sky renders from then on. */
    static void markSkyUnavailable() {
        skyUnavailable = true;
    }

    static void markGradeUnavailable() {
        gradeUnavailable = true;
    }

    /** True once the grading shader failed on this GPU; the menu then says so instead of showing dead sliders. */
    public static boolean gradeUnavailable() {
        return gradeUnavailable;
    }

    public static long timeOfDay(long serverTime) {
        UiSettings.Visuals visuals = settings();
        return atmosphereOn(visuals) ? TimeOverride.apply(visuals.timeMode, visuals.timeTicks, serverTime) : serverTime;
    }

    public static boolean clearWeather() {
        UiSettings.Visuals visuals = settings();
        return atmosphereOn(visuals) && visuals.weather == UiSettings.WeatherMode.CLEAR;
    }

    /**
     * Recolours open-air distance fog to the active sky's horizon. Only the colour is replaced: fog start and end
     * stay vanilla, so nothing becomes visible that was hidden.
     */
    public static void tintFog(Vector4f fogColor) {
        UiSettings.Visuals visuals = settings();
        if (visuals == null || !Boolean.TRUE.equals(visuals.fogSync)) {
            return;
        }
        SkyStyle sky = activeSky();
        if (sky != null) {
            fogColor.set(sky.horizonRed(), sky.horizonGreen(), sky.horizonBlue(), fogColor.w);
        }
    }

    /** The Lighting &amp; Color switch is on and no shader pack owns the frame. */
    public static boolean lightingActive() {
        UiSettings.Visuals visuals = settings();
        return visuals != null && visuals.lighting != null && Boolean.TRUE.equals(visuals.lighting.enabled)
                && !ShaderCompat.shaderPackActive();
    }

    /** Whether the world grading pass has anything to do this frame. */
    static boolean gradeActive() {
        if (gradeUnavailable || !lightingActive()) {
            return false;
        }
        return !GradeMath.neutral(contrast(), shadowDepth(), saturation());
    }

    /** Lightmap coordinate for first-person items and living models, darkened by the model shading strength. */
    public static int shadeModelLight(int packedLight) {
        if (!lightingActive()) {
            return packedLight;
        }
        float strength = percent(settings().lighting.modelShading) * LightingMath.daylightScale(skyLightFactor);
        return LightingMath.shadeLight(packedLight, strength);
    }

    /** Client tick: the sky light factor the vanilla lightmap is drawn with, so model shading eases off at night. */
    public static void tick(MinecraftClient client) {
        if (client.world == null || client.gameRenderer == null || !lightingActive()) {
            skyLightFactor = 1F;
            return;
        }
        Float factor = client.gameRenderer.getCamera().getEnvironmentAttributeInterpolator()
                .get(EnvironmentAttributes.SKY_LIGHT_FACTOR_VISUAL, 1F);
        skyLightFactor = factor == null ? 1F : factor;
    }

    static float contrast() {
        return percent(settings().lighting.contrast);
    }

    static float shadowDepth() {
        return percent(settings().lighting.shadowDepth);
    }

    static int saturation() {
        Integer value = settings().lighting.saturation;
        return value == null ? GradeMath.SATURATION_NEUTRAL : value;
    }

    /** Shadow tint: the active sky's cast when a custom sky is drawn, otherwise the lighting preset's own. */
    static int tintRgb() {
        SkyStyle sky = activeSky();
        return sky != null ? sky.ambientRgb() : LightingPresets.look(settings().lighting.preset).tintRgb();
    }

    /** The preset's tint at the preset's own shadow depth, fading out as the shadow slider is lowered. */
    static float tintStrength() {
        LightingPresets.Look look = LightingPresets.look(settings().lighting.preset);
        float reference = Math.max(1F, look.shadowDepth()) / 100F;
        return look.tintStrength() * Math.min(1F, shadowDepth() / reference);
    }

    private static float percent(Integer value) {
        return value == null ? 0F : Math.max(0F, Math.min(1F, value / 100F));
    }
}

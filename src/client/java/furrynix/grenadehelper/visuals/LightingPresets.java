package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;

/** The five curated looks behind the preset selector; slider values are percent. */
public final class LightingPresets {
    /** Slider values of a look, plus the shadow tint used when no custom sky supplies one and its strength. */
    public record Look(int saturation, int contrast, int shadowDepth, int modelShading, int tintRgb, float tintStrength) {
    }

    private static final Look DEFAULT = new Look(100, 30, 25, 30, 0xFFFFFF, 0F);
    private static final Look VIBRANT = new Look(165, 25, 15, 20, 0xFFFFFF, 0F);
    private static final Look TACTICAL = new Look(115, 55, 35, 45, 0xDCE8FF, 0.18F);
    private static final Look MOODY_DUSK = new Look(85, 40, 55, 55, 0xE2C6FF, 0.40F);
    private static final Look DEEP_SHADOW = new Look(100, 65, 80, 70, 0xCFDCFF, 0.25F);

    private LightingPresets() {
    }

    /** The look of a built-in preset; CUSTOM shares the default's untinted shadows. */
    public static Look look(UiSettings.LightingPreset preset) {
        return switch (preset == null ? UiSettings.LightingPreset.DEFAULT : preset) {
            case VIBRANT -> VIBRANT;
            case TACTICAL -> TACTICAL;
            case MOODY_DUSK -> MOODY_DUSK;
            case DEEP_SHADOW -> DEEP_SHADOW;
            case DEFAULT, CUSTOM -> DEFAULT;
        };
    }

    public static void apply(UiSettings.Lighting lighting, UiSettings.LightingPreset preset) {
        Look look = look(preset);
        lighting.preset = preset == UiSettings.LightingPreset.CUSTOM ? UiSettings.LightingPreset.DEFAULT : preset;
        lighting.saturation = look.saturation();
        lighting.contrast = look.contrast();
        lighting.shadowDepth = look.shadowDepth();
        lighting.modelShading = look.modelShading();
    }

    /** The preset whose values the sliders currently show, or CUSTOM. */
    public static UiSettings.LightingPreset match(UiSettings.Lighting lighting) {
        for (UiSettings.LightingPreset preset : UiSettings.LightingPreset.values()) {
            if (preset == UiSettings.LightingPreset.CUSTOM) {
                continue;
            }
            Look look = look(preset);
            if (look.saturation() == value(lighting.saturation) && look.contrast() == value(lighting.contrast)
                    && look.shadowDepth() == value(lighting.shadowDepth) && look.modelShading() == value(lighting.modelShading)) {
                return preset;
            }
        }
        return UiSettings.LightingPreset.CUSTOM;
    }

    private static int value(Integer percent) {
        return percent == null ? -1 : percent;
    }
}

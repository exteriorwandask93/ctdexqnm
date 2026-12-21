package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;

/**
 * Per-sky constants the Java side needs: the id the sky shader switches on, the horizon colour that distance fog is
 * tinted to, the cast the sky gives to shadows, and a zenith colour for menu swatches.
 */
public enum SkyStyle {
    AURORA_NIGHT(UiSettings.SkyPreset.AURORA_NIGHT, 1, 0x0D2233, 0x9FE8D0, 0x040817),
    COSMIC_NEBULA(UiSettings.SkyPreset.COSMIC_NEBULA, 2, 0x1B1238, 0xC9B4FF, 0x06030F),
    SYNTHWAVE_DUSK(UiSettings.SkyPreset.SYNTHWAVE_DUSK, 3, 0xE8795C, 0xFFB8E8, 0x1A0B3D),
    CRIMSON_SUNSET(UiSettings.SkyPreset.CRIMSON_SUNSET, 4, 0xE0703C, 0xFFC8A0, 0x2A2350),
    MOODY_OVERCAST(UiSettings.SkyPreset.MOODY_OVERCAST, 5, 0x8794A3, 0xD4E0F0, 0x56616F),
    STARRY_MIDNIGHT(UiSettings.SkyPreset.STARRY_MIDNIGHT, 6, 0x111B3C, 0xB8C8FF, 0x03061A),
    BLACK_HOLE(UiSettings.SkyPreset.BLACK_HOLE, 7, 0x10101A, 0xDFDBED, 0x04040A),
    SOLAR_VORTEX(UiSettings.SkyPreset.SOLAR_VORTEX, 8, 0x392A23, 0xFFE0AB, 0x100D12),
    MIDNIGHT_INDIGO(UiSettings.SkyPreset.MIDNIGHT_INDIGO, 9, 0x10183B, 0x8DABFF, 0x03081D),
    SILVER_STORM(UiSettings.SkyPreset.SILVER_STORM, 10, 0x45464E, 0xD6DEF0, 0x1D1D24),
    BLOOD_ECLIPSE(UiSettings.SkyPreset.BLOOD_ECLIPSE, 11, 0x380D19, 0xFF8792, 0x10040E),
    ASTRAL_RIFT(UiSettings.SkyPreset.ASTRAL_RIFT, 12, 0x221447, 0xA5CCFF, 0x090421);

    private final UiSettings.SkyPreset preset;
    private final int shaderId;
    private final int horizonRgb;
    private final int ambientRgb;
    private final int zenithRgb;

    SkyStyle(UiSettings.SkyPreset preset, int shaderId, int horizonRgb, int ambientRgb, int zenithRgb) {
        this.preset = preset;
        this.shaderId = shaderId;
        this.horizonRgb = horizonRgb;
        this.ambientRgb = ambientRgb;
        this.zenithRgb = zenithRgb;
    }

    /** The style of a custom sky, or null for {@link UiSettings.SkyPreset#SERVER}. */
    public static SkyStyle of(UiSettings.SkyPreset preset) {
        if (preset == null || preset == UiSettings.SkyPreset.SERVER) {
            return null;
        }
        for (SkyStyle style : values()) {
            if (style.preset == preset) {
                return style;
            }
        }
        return null;
    }

    public UiSettings.SkyPreset preset() {
        return preset;
    }

    public int shaderId() {
        return shaderId;
    }

    public int horizonRgb() {
        return horizonRgb;
    }

    public int ambientRgb() {
        return ambientRgb;
    }

    public int zenithRgb() {
        return zenithRgb;
    }

    public float horizonRed() {
        return (horizonRgb >> 16 & 0xFF) / 255F;
    }

    public float horizonGreen() {
        return (horizonRgb >> 8 & 0xFF) / 255F;
    }

    public float horizonBlue() {
        return (horizonRgb & 0xFF) / 255F;
    }
}

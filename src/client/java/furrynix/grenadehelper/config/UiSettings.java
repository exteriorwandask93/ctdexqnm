package furrynix.grenadehelper.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class UiSettings {
    public static final int SCHEMA_VERSION = 7;
    private static final Pattern HEX = Pattern.compile("^#?([0-9A-Fa-f]{3}|[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$");

    public int schemaVersion = SCHEMA_VERSION;
    public Theme theme = new Theme();
    public Glass glass = new Glass();
    public Hud hud = new Hud();
    public Display display = new Display();
    /** Menu colours, gradient and background texture (0.1.2+). Every field is optional; null colours mean "derived". */
    public Style style = new Style();
    /** Optional-update banner state (0.1.3+). */
    public Updates updates = new Updates();
    /** Anti-AFK auto-jump (0.1.5+); missing in older files means off. */
    public AntiAfk afk = new AntiAfk();
    /** Client-side sky, time, weather and lighting overrides (0.1.6+); missing in older files means all off. */
    public Visuals visuals = new Visuals();

    public enum Density { COMFORTABLE, COMPACT }

    public enum BlurMode { MINECRAFT, OFF }

    /** SERVER keeps the sky the server and resource pack define; every other value draws a custom sky. */
    public enum SkyPreset { SERVER, AURORA_NIGHT, COSMIC_NEBULA, SYNTHWAVE_DUSK, CRIMSON_SUNSET, MOODY_OVERCAST,
        STARRY_MIDNIGHT, BLACK_HOLE, SOLAR_VORTEX, MIDNIGHT_INDIGO, SILVER_STORM, BLOOD_ECLIPSE, ASTRAL_RIFT,
        SAKURA_TWILIGHT, DEEP_VOID, PEARL_HALO, TIDAL_LIGHT, EMBER_RAIN, PRISM_ARC, IMAGE, SOLID }
    public enum FontFace { INTER, ONEST, MANROPE, RUBIK, JETBRAINS, VANILLA }
    public enum EffectColor { ACCENT, CUSTOM, RAINBOW, GRADIENT }
    public enum JumpStyle { TACTICAL, NEON, DOUBLE }
    public enum Shape { STARS, SNOWFLAKES, SPARKS, HEARTS, LIGHTNING, ORBS, MIX }
    public enum Drift { FLOAT, FALL, RISE }
    public enum OutlineStyle { CRISP, NEON, FILL }

    /** SERVER follows the world clock; CUSTOM uses {@link Visuals#timeTicks}. */
    public enum TimeMode { SERVER, DAWN, NOON, SUNSET, NIGHT, CUSTOM }

    public enum WeatherMode { SERVER, CLEAR }

    /** CUSTOM marks slider values that no longer match a built-in preset. */
    public enum LightingPreset { DEFAULT, VIBRANT, TACTICAL, MOODY_DUSK, DEEP_SHADOW, CUSTOM }

    public enum GradientDirection { HORIZONTAL, VERTICAL, DIAGONAL }

    public enum BackgroundTexture { NONE, GRAIN, DOTS, BLUEPRINT, HATCH, CARBON, MESH }

    /** Floating particles behind the menu (0.1.5+). AUTO follows the active preset; OFF draws none. */
    public enum ParticleStyle { AUTO, OFF, MOTES, EMBERS, SNOW, PETALS, STARS, FIREFLIES }
    /** Base palette of the menu (0.1.7+): obsidian or paper. */
    public enum BaseMode { DARK, LIGHT }
    /** SOLID draws opaque panels; TRANSLUCENT keeps the glass look with the blurred world behind it. */
    public enum DisplayMode { SOLID, TRANSLUCENT }
    /** Menu language (0.1.7+), switched live from the command bar and independent of Minecraft's own. */
    public enum Language { RU, EN }
    /** What the client colour is applied to; an unchecked group keeps the neutral colours of the base mode. */
    public enum AccentScope { BACKGROUND, SURFACES, TEXT, BORDERS }
    /** Sidebar destinations (0.1.7+). ALL and FAVORITES are views over the client modules. */
    public enum Section { ALL, VISUALS, HUD, INTERFACE, FAVORITES }

    public static final class Theme {
        public boolean customMainMenu = true;
        public String accent = "#4168FF";
        public Density density = Density.COMFORTABLE;
        public Boolean customFont = true;
        public FontFace font = FontFace.INTER;
        public Boolean reduceMotion = false;
        /** Personal like density and motion: presets and theme codes never change it. */
        public ParticleStyle particles = ParticleStyle.AUTO;
        public BaseMode baseMode = BaseMode.DARK;
        public DisplayMode displayMode = DisplayMode.SOLID;
        public Language language = Language.RU;
        public List<AccentScope> accentScope = new ArrayList<>(List.of(AccentScope.values()));
        public Section lastSection = Section.ALL;
        public Boolean sidebarCollapsed = false;
        /** Module cards collapsed to single-row header strips. */
        public Boolean compactCards = false;
        /** Starred module ids, in the order they were starred. */
        public List<String> favorites = new ArrayList<>();
        /** Module id to GLFW key code of its toggle bind; modules without an entry have none. */
        public Map<String, Integer> moduleBinds = new LinkedHashMap<>();
    }

    public static final class Glass {
        public BlurMode blurMode = BlurMode.MINECRAFT;
        public Integer panelOpacity = 60;
        public Integer specularIntensity = 100;
        public Integer frost = 30;
        public Integer scrimOpacity = 45;
        /** 0 follows Minecraft's own menu blur setting; 1-10 overrides the blur radius while the menu is open. */
        public Integer blurStrength = 0;
        public Integer cornerRadius = 10;
        public Integer borderWidth = 1;
        /** Percent of the original edge strength (100 = original look). */
        public Integer borderOpacity = 100;
    }

    public static final class Style {
        /** Gradient end colour; null derives it from the primary accent. */
        public String secondaryAccent;
        /** Optional base colours; null keeps the original accent-tinted glass. */
        public String panelColor;
        public String surfaceColor;
        public String borderColor;
        public String textColor;
        public Boolean gradient = false;
        public GradientDirection gradientDirection = GradientDirection.HORIZONTAL;
        public Boolean gradientAnimate = false;
        public Boolean gradientBorder = false;
        /** Client colour follows the base mode (white on obsidian, ink on paper) instead of {@code theme.accent}. */
        public Boolean monochrome = true;
        public BackgroundTexture texture = BackgroundTexture.NONE;
        public Integer textureOpacity = 35;
        public Integer textureScale = 100;
    }

    public static final class Display {
        public boolean borderlessFullscreen;
        public boolean autoSwitchDisplayMode;
        public int displayModeWidth;
        public int displayModeHeight;
        public int displayModeRefreshHz;
    }

    public static final class Hud {
        public InfoOverlay overlay = new InfoOverlay();
        public Music music = new Music();
        public Keystrokes keystrokes = new Keystrokes();
        public boolean tiktokEnabled;
        public String tiktokProxy = "";
        public boolean tiktokStretchCompensate;
        public boolean tiktokHideWhenInactive;
        public int tiktokWidth = 108;
        public int tiktokHeight;
        public int tiktokOpacity = 90;
        public InfoOverlay tiktokPosition = new InfoOverlay();
    }

    public static class InfoOverlay {
        public static final int DEFAULT_MARGIN = 6;

        public Boolean enabled = true;
        /** Distance in GUI pixels from the anchored screen edge; clamped to the window when drawn. */
        public Integer offsetX = DEFAULT_MARGIN;
        public Integer offsetY = DEFAULT_MARGIN;
        /** Edge the offsets are measured from, so the bar keeps its corner when the window is resized. */
        public Boolean anchorRight = false;
        public Boolean anchorBottom = false;

        public void resetPosition() {
            offsetX = DEFAULT_MARGIN;
            offsetY = DEFAULT_MARGIN;
            anchorRight = false;
            anchorBottom = false;
        }
    }

    public static final class Keystrokes extends InfoOverlay {
        public boolean showWasd = true;
        public boolean showMouse = true;
        public boolean showSpace = true;
        public int scale = 100;
        public int opacity = 100;

        public Keystrokes() {
            enabled = false;
            resetPosition();
        }

        public boolean hasElements() {
            return showWasd || showMouse || showSpace;
        }

        @Override
        public void resetPosition() {
            super.resetPosition();
            anchorRight = true;
            offsetY = 44;
        }
    }

    public static final class AntiAfk {
        /** One automatic jump after every 3 minutes without input. */
        public Boolean enabled = false;
    }

    public enum ControlsMode { ALWAYS, CURSOR_FREE }

    public static final class Music {
        public boolean showControls = true;
        public ControlsMode controlsMode = ControlsMode.ALWAYS;
        public boolean enabled;
        public boolean showArtist = true;
        public boolean showProgress = true;
        public boolean showCover;
        public boolean hidePaused = true;
        public boolean compact;
        public boolean centered = true;
        public boolean anchorRight;
        public boolean anchorBottom;
        public int offsetX;
        public int offsetY = 6;
    }

    public abstract static class Effect {
        public boolean enabled;
        public int opacity = 85;
        public EffectColor colorMode = EffectColor.ACCENT;
        public String color = "#66DDFF";

        void normalizeColor(EffectColor extra) {
            opacity = Math.clamp(opacity, 0, 100);
            if (colorMode == null || (colorMode != EffectColor.CUSTOM && colorMode != extra)) {
                colorMode = EffectColor.ACCENT;
            }
            color = UiSettings.color(color, "#66DDFF");
        }
    }

    public static final class Jump extends Effect {
        public JumpStyle style = JumpStyle.TACTICAL;
        public int radius = 150; // hundredths of a block
        public int duration = 800; // ms
    }

    public static final class Particles extends Effect {
        public Shape shape = Shape.STARS;
        public Drift drift = Drift.FLOAT;
        public int count = 80;
        public int speed = 100;
        public int size = 15; // hundredths of a block
    }

    public static final class Outline extends Effect {
        public OutlineStyle style = OutlineStyle.NEON;
        public int thickness = 2;
        public int glow = 60;
    }

    public static final class Visuals {
        public boolean motionBlurEnabled;
        public int motionBlurStrength = 45;
        public int skySpeed = 100;
        public String skyColor = "#7799DD";
        public String skyImage = "";
        public int skyBrightness = 100;
        public int skyRotation;
        public boolean panoramic;
        public Jump jump = new Jump();
        public Particles particles = new Particles();
        public Outline outline = new Outline();
        public SkyPreset sky = SkyPreset.SERVER;
        public TimeMode timeMode = TimeMode.SERVER;
        /** Time of day for {@link TimeMode#CUSTOM} in ticks: 0 sunrise, 6000 noon, 12000 sunset, 18000 midnight. */
        public Integer timeTicks = 6000;
        public WeatherMode weather = WeatherMode.SERVER;
        /** Tints distance fog and the horizon to the active custom sky; only the colour changes, never the range. */
        public Boolean fogSync = true;
        /** Master switch of the sky, time, weather and fog overrides (0.1.7+); missing in older files means on. */
        public Boolean atmosphere = true;
        public Lighting lighting = new Lighting();
    }

    /** World lighting and contrast; all strengths are percent of the supported range. */
    public static final class Lighting {
        public Boolean enabled = false;
        public LightingPreset preset = LightingPreset.DEFAULT;
        public Integer contrast = 30;
        public Integer shadowDepth = 25;
        public Integer modelShading = 30;
        /** World saturation in percent (0.1.7+): 100 leaves colours unchanged, 200 is the strongest boost. */
        public Integer saturation = 100;
    }

    public static final class Updates {
        /** Optional version whose menu banner the player dismissed; null shows the banner for any newer version. */
        public String dismissedBannerVersion;
    }

    /** Fills missing sections with defaults and clamps every value into its documented range. */
    public UiSettings normalize() {
        int loadedVersion = schemaVersion;
        schemaVersion = Math.max(SCHEMA_VERSION, schemaVersion);

        Theme defTheme = new Theme();
        if (theme == null) {
            theme = defTheme;
        }
        theme.accent = color(theme.accent, defTheme.accent);
        theme.density = theme.density == null ? defTheme.density : theme.density;
        if (loadedVersion < 7 || theme.font == null) {
            theme.font = Boolean.FALSE.equals(theme.customFont) ? FontFace.VANILLA : FontFace.INTER;
        }
        theme.customFont = theme.font != FontFace.VANILLA;
        theme.reduceMotion = theme.reduceMotion == null ? defTheme.reduceMotion : theme.reduceMotion;
        theme.particles = theme.particles == null ? defTheme.particles : theme.particles;
        theme.baseMode = theme.baseMode == null ? defTheme.baseMode : theme.baseMode;
        theme.displayMode = theme.displayMode == null ? defTheme.displayMode : theme.displayMode;
        theme.language = theme.language == null ? defTheme.language : theme.language;
        List<AccentScope> scope = new ArrayList<>();
        for (AccentScope group : AccentScope.values()) {
            if (theme.accentScope == null || theme.accentScope.contains(group)) {
                scope.add(group);
            }
        }
        theme.accentScope = scope;
        if (theme.lastSection == null) {
            theme.lastSection = Section.ALL;
        }
        theme.sidebarCollapsed = theme.sidebarCollapsed == null ? defTheme.sidebarCollapsed : theme.sidebarCollapsed;
        theme.compactCards = theme.compactCards == null ? defTheme.compactCards : theme.compactCards;
        List<String> favorites = new ArrayList<>();
        if (theme.favorites != null) {
            for (String id : theme.favorites) {
                if (id != null && !id.isBlank() && !favorites.contains(id) && favorites.size() < 64) {
                    favorites.add(id);
                }
            }
        }
        theme.favorites = favorites;
        Map<String, Integer> binds = new LinkedHashMap<>();
        if (theme.moduleBinds != null) {
            theme.moduleBinds.forEach((id, key) -> {
                if (id != null && !id.isBlank() && key != null && key > 0 && key <= 348 && binds.size() < 64) {
                    binds.put(id, key);
                }
            });
        }
        theme.moduleBinds = binds;

        Glass defGlass = new Glass();
        if (glass == null) {
            glass = defGlass;
        }
        glass.blurMode = glass.blurMode == null ? defGlass.blurMode : glass.blurMode;
        glass.panelOpacity = clamp(glass.panelOpacity, 30, 100, defGlass.panelOpacity);
        glass.specularIntensity = clamp(glass.specularIntensity, 0, 100, defGlass.specularIntensity);
        glass.frost = clamp(glass.frost, 0, 100, defGlass.frost);
        glass.scrimOpacity = clamp(glass.scrimOpacity, 0, 90, defGlass.scrimOpacity);
        glass.blurStrength = clamp(glass.blurStrength, 0, 10, defGlass.blurStrength);
        glass.cornerRadius = clamp(glass.cornerRadius, 0, 10, defGlass.cornerRadius);
        glass.borderWidth = clamp(glass.borderWidth, 0, 3, defGlass.borderWidth);
        glass.borderOpacity = clamp(glass.borderOpacity, 0, 200, defGlass.borderOpacity);

        Style defStyle = new Style();
        if (style == null) {
            style = defStyle;
        }
        style.secondaryAccent = optionalColor(style.secondaryAccent);
        style.panelColor = optionalColor(style.panelColor);
        style.surfaceColor = optionalColor(style.surfaceColor);
        style.borderColor = optionalColor(style.borderColor);
        style.textColor = optionalColor(style.textColor);
        style.gradient = style.gradient == null ? defStyle.gradient : style.gradient;
        style.gradientDirection = style.gradientDirection == null ? defStyle.gradientDirection : style.gradientDirection;
        style.gradientAnimate = style.gradientAnimate == null ? defStyle.gradientAnimate : style.gradientAnimate;
        style.gradientBorder = style.gradientBorder == null ? defStyle.gradientBorder : style.gradientBorder;
        style.monochrome = style.monochrome == null ? defStyle.monochrome : style.monochrome;
        style.texture = style.texture == null ? defStyle.texture : style.texture;
        style.textureOpacity = clamp(style.textureOpacity, 0, 100, defStyle.textureOpacity);
        style.textureScale = clamp(style.textureScale, 50, 200, defStyle.textureScale);

        if (display == null) display = new Display();
        if (display.displayModeWidth <= 0 || display.displayModeHeight <= 0 || display.displayModeRefreshHz <= 0) {
            display.displayModeWidth = display.displayModeHeight = display.displayModeRefreshHz = 0;
        }
        Hud defHud = new Hud();
        if (hud == null) {
            hud = defHud;
        }
        if (hud.overlay == null) {
            hud.overlay = new InfoOverlay();
        }
        if (hud.music == null) {
            hud.music = new Music();
        }
        if (hud.music.controlsMode == null) {
            hud.music.controlsMode = ControlsMode.ALWAYS;
        }
        hud.music.offsetX = Math.clamp(hud.music.offsetX, 0, 16_384);
        hud.music.offsetY = Math.clamp(hud.music.offsetY, 0, 16_384);
        if (hud.keystrokes == null) {
            hud.keystrokes = new Keystrokes();
        }
        Keystrokes keys = hud.keystrokes;
        keys.enabled = Boolean.TRUE.equals(keys.enabled);
        keys.scale = Math.clamp(keys.scale, 60, 180);
        keys.opacity = Math.clamp(keys.opacity, 10, 100);
        keys.offsetX = clamp(keys.offsetX, 0, 16_384, InfoOverlay.DEFAULT_MARGIN);
        keys.offsetY = clamp(keys.offsetY, 0, 16_384, 44);
        keys.anchorRight = !Boolean.FALSE.equals(keys.anchorRight);
        keys.anchorBottom = Boolean.TRUE.equals(keys.anchorBottom);
        var proxy = TikTokProxy.normalize(hud.tiktokProxy);
        // Do not silently connect directly when an on-disk proxy is malformed.
        if (proxy.isEmpty()) hud.tiktokEnabled = false;
        hud.tiktokProxy = proxy.orElse("");
        hud.tiktokWidth = Math.clamp(hud.tiktokWidth, 1, 16_384);
        // v1.2.0 stored only the width in GUI units.
        if (hud.tiktokHeight <= 0) hud.tiktokHeight = Math.round(hud.tiktokWidth * 16F / 9);
        hud.tiktokHeight = Math.min(hud.tiktokHeight, 16_384);
        hud.tiktokOpacity = Math.clamp(hud.tiktokOpacity, 10, 100);
        if (hud.tiktokPosition == null) hud.tiktokPosition = new InfoOverlay();
        normalizePosition(hud.tiktokPosition);
        InfoOverlay overlay = hud.overlay;
        overlay.enabled = overlay.enabled == null ? Boolean.TRUE : overlay.enabled;
        normalizePosition(overlay);

        if (updates == null) {
            updates = new Updates();
        }
        if (updates.dismissedBannerVersion != null && updates.dismissedBannerVersion.isBlank()) {
            updates.dismissedBannerVersion = null;
        }

        if (afk == null) {
            afk = new AntiAfk();
        }
        afk.enabled = afk.enabled == null ? Boolean.FALSE : afk.enabled;

        Visuals defVisuals = new Visuals();
        if (visuals == null) {
            visuals = defVisuals;
        }
        visuals.skyBrightness = Math.clamp(visuals.skyBrightness, 0, 150);
        visuals.skyRotation = Math.clamp(visuals.skyRotation, 0, 360);
        if (visuals.skyImage == null) visuals.skyImage = "";
        visuals.skyColor = optionalColor(visuals.skyColor);
        if (visuals.skyColor == null) visuals.skyColor = defVisuals.skyColor;
        visuals.motionBlurStrength = Math.clamp(visuals.motionBlurStrength, 5, 100);
        visuals.skySpeed = Math.clamp(visuals.skySpeed, 20, 250);
        if (visuals.jump == null) visuals.jump = defVisuals.jump;
        Jump jump = visuals.jump;
        jump.normalizeColor(null);
        if (jump.style == null) jump.style = JumpStyle.TACTICAL;
        jump.radius = Math.clamp(jump.radius, 80, 250);
        jump.duration = Math.clamp(jump.duration, 300, 1200);

        if (visuals.particles == null) visuals.particles = defVisuals.particles;
        Particles particles = visuals.particles;
        particles.normalizeColor(EffectColor.RAINBOW);
        if (particles.shape == null) particles.shape = Shape.STARS;
        if (particles.drift == null) particles.drift = Drift.FLOAT;
        particles.count = Math.clamp(particles.count, 20, 250);
        particles.speed = Math.clamp(particles.speed, 20, 300);
        particles.size = Math.clamp(particles.size, 5, 60);

        if (visuals.outline == null) visuals.outline = defVisuals.outline;
        Outline outline = visuals.outline;
        outline.normalizeColor(EffectColor.GRADIENT);
        if (outline.style == null) outline.style = OutlineStyle.NEON;
        outline.thickness = Math.clamp(outline.thickness, 1, 4);
        outline.glow = Math.clamp(outline.glow, 0, 100);
        visuals.sky = visuals.sky == null ? defVisuals.sky : visuals.sky;
        visuals.timeMode = visuals.timeMode == null ? defVisuals.timeMode : visuals.timeMode;
        visuals.timeTicks = clamp(visuals.timeTicks, 0, 23_999, defVisuals.timeTicks);
        visuals.weather = visuals.weather == null ? defVisuals.weather : visuals.weather;
        visuals.fogSync = visuals.fogSync == null ? defVisuals.fogSync : visuals.fogSync;
        visuals.atmosphere = visuals.atmosphere == null ? defVisuals.atmosphere : visuals.atmosphere;
        Lighting defLighting = new Lighting();
        if (visuals.lighting == null) {
            visuals.lighting = defLighting;
        }
        Lighting lighting = visuals.lighting;
        lighting.enabled = lighting.enabled == null ? defLighting.enabled : lighting.enabled;
        lighting.preset = lighting.preset == null ? defLighting.preset : lighting.preset;
        lighting.contrast = clamp(lighting.contrast, 0, 100, defLighting.contrast);
        lighting.shadowDepth = clamp(lighting.shadowDepth, 0, 100, defLighting.shadowDepth);
        lighting.modelShading = clamp(lighting.modelShading, 0, 100, defLighting.modelShading);
        lighting.saturation = clamp(lighting.saturation, 0, 200, defLighting.saturation);

        return this;
    }

    public static boolean isValidHex(String value) {
        return value != null && HEX.matcher(value.trim()).matches();
    }

    /** Parses #RGB, #RRGGBB or #AARRGGBB (leading # optional) into opaque-by-default ARGB. */
    public static int parseColor(String value, int fallback) {
        if (!isValidHex(value)) {
            return fallback;
        }
        String hex = value.trim();
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        }
        if (hex.length() == 3) {
            hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
        }
        long parsed = Long.parseLong(hex, 16);
        return hex.length() == 6 ? (int) (0xFF000000L | parsed) : (int) parsed;
    }

    public static String toHex(int argb) {
        int alpha = (argb >>> 24) & 0xFF;
        if (alpha == 0xFF || alpha == 0) {
            return String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
        }
        return String.format(Locale.ROOT, "#%08X", argb);
    }

    private static String color(String value, String fallback) {
        if (!isValidHex(value)) {
            return fallback;
        }
        return toHex(parseColor(value, 0xFF000000));
    }

    /** Valid colours are canonicalised to opaque #RRGGBB; anything else (including blank) becomes null ("derived"). */
    static String optionalColor(String value) {
        if (value == null || !isValidHex(value)) {
            return null;
        }
        return toHex(parseColor(value, 0xFF000000) | 0xFF000000);
    }

    private static void normalizePosition(InfoOverlay overlay) {
        overlay.offsetX = clamp(overlay.offsetX, 0, 16_384, InfoOverlay.DEFAULT_MARGIN);
        overlay.offsetY = clamp(overlay.offsetY, 0, 16_384, InfoOverlay.DEFAULT_MARGIN);
        overlay.anchorRight = overlay.anchorRight == null ? Boolean.FALSE : overlay.anchorRight;
        overlay.anchorBottom = overlay.anchorBottom == null ? Boolean.FALSE : overlay.anchorBottom;
    }

    private static Integer clamp(Integer value, int min, int max, Integer fallback) {
        if (value == null) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static Double clamp(Double value, double min, double max, Double fallback) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }
}

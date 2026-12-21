package furrynix.grenadehelper.config;

import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Built-in menu looks. {@code mono} is the 0.1.7 default: obsidian (or paper) with a monochrome client colour.
 * {@code default} is the original liquid-glass appearance. Presets and theme codes only touch the
 * appearance subset (accent, {@link UiSettings.Style}, {@link UiSettings.Glass}); each preset also names the
 * background particles that suit it, used while the player's particle setting is AUTO.
 */
public final class ThemePresets {
    private static final Gson GSON = new Gson();

    public record Preset(String id, UiSettings.ParticleStyle particles, Consumer<UiSettings> customize) {
        public String translationKey() {
            return "fc.ui.appearance.preset." + id;
        }

        /** Fresh settings object holding this preset's appearance. */
        public UiSettings build() {
            UiSettings settings = new UiSettings();
            // Every look but the monochrome default brings its own accent.
            settings.style.monochrome = false;
            customize.accept(settings);
            return settings.normalize();
        }
    }

    public static final Preset MONO = new Preset("mono", UiSettings.ParticleStyle.STARS, settings -> settings.style.monochrome = true);
    public static final Preset DEFAULT = new Preset("default", UiSettings.ParticleStyle.MOTES, settings -> {
    });

    public static final List<Preset> ALL = List.of(
            MONO,
            DEFAULT,
            // Indigo night sky: violet to cyan gradient over a slow colour mesh.
            new Preset("midnight", UiSettings.ParticleStyle.STARS, s -> {
                s.theme.accent = "#8B6CFF";
                s.style.secondaryAccent = "#38BDF8";
                s.style.gradient = true;
                s.style.gradientDirection = UiSettings.GradientDirection.DIAGONAL;
                s.style.gradientBorder = true;
                s.style.gradientAnimate = true;
                s.style.panelColor = "#0B0D1F";
                s.style.surfaceColor = "#161A3A";
                s.style.borderColor = "#A9A6FF";
                s.style.textColor = "#EEEDFF";
                s.style.texture = UiSettings.BackgroundTexture.MESH;
                s.style.textureOpacity = 44;
                s.glass.panelOpacity = 74;
            }),
            // Drafting table: flat cyan ink, sharp corners and bright rules on deep navy.
            new Preset("blueprint", UiSettings.ParticleStyle.MOTES, s -> {
                s.theme.accent = "#29B6FF";
                s.style.panelColor = "#081A30";
                s.style.surfaceColor = "#0E2947";
                s.style.borderColor = "#6CCBFF";
                s.style.textColor = "#E6F4FF";
                s.style.texture = UiSettings.BackgroundTexture.BLUEPRINT;
                s.style.textureOpacity = 34;
                s.glass.cornerRadius = 4;
                s.glass.borderOpacity = 150;
                s.glass.panelOpacity = 82;
            }),
            // Banked fire: orange to amber over warm charcoal.
            new Preset("ember", UiSettings.ParticleStyle.EMBERS, s -> {
                s.theme.accent = "#FF6B3D";
                s.style.secondaryAccent = "#FFC24B";
                s.style.gradient = true;
                s.style.gradientDirection = UiSettings.GradientDirection.HORIZONTAL;
                s.style.gradientBorder = true;
                s.style.panelColor = "#1A100D";
                s.style.surfaceColor = "#2A1813";
                s.style.borderColor = "#FFB48A";
                s.style.textColor = "#FFF1E8";
                s.style.texture = UiSettings.BackgroundTexture.GRAIN;
                s.style.textureOpacity = 45;
                s.glass.panelOpacity = 74;
            }),
            // Matte weave with a single mint signal colour.
            new Preset("carbon", UiSettings.ParticleStyle.MOTES, s -> {
                s.theme.accent = "#2FD9A4";
                s.style.panelColor = "#0C0E10";
                s.style.surfaceColor = "#16191C";
                s.style.borderColor = "#55606A";
                s.style.textColor = "#E8EDF0";
                s.style.texture = UiSettings.BackgroundTexture.CARBON;
                s.style.textureOpacity = 50;
                s.glass.cornerRadius = 5;
                s.glass.borderOpacity = 130;
                s.glass.panelOpacity = 88;
            }),
            // Spring evening: pink to lilac on plum.
            new Preset("sakura", UiSettings.ParticleStyle.PETALS, s -> {
                s.theme.accent = "#FF5FA8";
                s.style.secondaryAccent = "#B48CFF";
                s.style.gradient = true;
                s.style.gradientDirection = UiSettings.GradientDirection.VERTICAL;
                s.style.gradientAnimate = true;
                s.style.gradientBorder = true;
                s.style.panelColor = "#1B0F21";
                s.style.surfaceColor = "#2B1832";
                s.style.borderColor = "#FFB9DC";
                s.style.textColor = "#FFF0F7";
                s.style.texture = UiSettings.BackgroundTexture.DOTS;
                s.style.textureOpacity = 30;
                s.glass.panelOpacity = 70;
            }),
            // Northern lights: emerald to violet drifting over dark teal.
            new Preset("aurora", UiSettings.ParticleStyle.FIREFLIES, s -> {
                s.theme.accent = "#2EE6A8";
                s.style.secondaryAccent = "#7C6CFF";
                s.style.gradient = true;
                s.style.gradientDirection = UiSettings.GradientDirection.DIAGONAL;
                s.style.gradientAnimate = true;
                s.style.gradientBorder = true;
                s.style.panelColor = "#07171A";
                s.style.surfaceColor = "#0E262B";
                s.style.borderColor = "#8FF5D2";
                s.style.textColor = "#E9FFF8";
                s.style.texture = UiSettings.BackgroundTexture.MESH;
                s.style.textureOpacity = 50;
                s.glass.panelOpacity = 72;
            }),
            // Frosted ice: pale blue on slate with heavy frost and a bright rim.
            new Preset("glacier", UiSettings.ParticleStyle.SNOW, s -> {
                s.theme.accent = "#7FD4FF";
                s.style.secondaryAccent = "#C9B8FF";
                s.style.gradient = true;
                s.style.gradientDirection = UiSettings.GradientDirection.VERTICAL;
                s.style.panelColor = "#0E1722";
                s.style.surfaceColor = "#1A2838";
                s.style.borderColor = "#D6ECFF";
                s.style.textColor = "#F1F8FF";
                s.style.texture = UiSettings.BackgroundTexture.GRAIN;
                s.style.textureOpacity = 22;
                s.glass.frost = 70;
                s.glass.borderOpacity = 140;
                s.glass.panelOpacity = 66;
            })
    );

    /** The 0.1.4 values of the presets that were refreshed in 0.1.5, by id; used once to move untouched looks over. */
    private static final List<Preset> LEGACY = List.of(
            new Preset("midnight", UiSettings.ParticleStyle.STARS, s -> {
                s.theme.accent = "#7C5CFF";
                s.style.secondaryAccent = "#00B3FF";
                s.style.gradient = true;
                s.style.gradientDirection = UiSettings.GradientDirection.DIAGONAL;
                s.style.gradientBorder = true;
                s.style.panelColor = "#0C0E1C";
                s.style.texture = UiSettings.BackgroundTexture.MESH;
                s.style.textureOpacity = 40;
                s.glass.panelOpacity = 72;
            }),
            new Preset("blueprint", UiSettings.ParticleStyle.MOTES, s -> {
                s.theme.accent = "#00B3FF";
                s.style.panelColor = "#0A1A2E";
                s.style.surfaceColor = "#0F2740";
                s.style.borderColor = "#5CC8FF";
                s.style.texture = UiSettings.BackgroundTexture.BLUEPRINT;
                s.style.textureOpacity = 30;
                s.glass.cornerRadius = 4;
                s.glass.borderOpacity = 140;
                s.glass.panelOpacity = 80;
            }),
            new Preset("ember", UiSettings.ParticleStyle.EMBERS, s -> {
                s.theme.accent = "#FF6B3D";
                s.style.secondaryAccent = "#FFB547";
                s.style.gradient = true;
                s.style.gradientDirection = UiSettings.GradientDirection.HORIZONTAL;
                s.style.panelColor = "#1A1210";
                s.style.surfaceColor = "#261A16";
                s.style.texture = UiSettings.BackgroundTexture.GRAIN;
                s.style.textureOpacity = 40;
                s.glass.panelOpacity = 70;
            }),
            new Preset("carbon", UiSettings.ParticleStyle.MOTES, s -> {
                s.theme.accent = "#20C997";
                s.style.panelColor = "#0D0F11";
                s.style.surfaceColor = "#171A1D";
                s.style.borderColor = "#3A4148";
                s.style.texture = UiSettings.BackgroundTexture.CARBON;
                s.style.textureOpacity = 45;
                s.glass.cornerRadius = 5;
                s.glass.panelOpacity = 85;
            }),
            new Preset("sakura", UiSettings.ParticleStyle.PETALS, s -> {
                s.theme.accent = "#FF4FA3";
                s.style.secondaryAccent = "#B07CFF";
                s.style.gradient = true;
                s.style.gradientDirection = UiSettings.GradientDirection.VERTICAL;
                s.style.gradientAnimate = true;
                s.style.panelColor = "#1A1020";
                s.style.textColor = "#FFF0F7";
                s.style.texture = UiSettings.BackgroundTexture.DOTS;
                s.style.textureOpacity = 30;
            })
    );

    private static List<String> fingerprints;

    private ThemePresets() {
    }

    public static void apply(Preset preset, UiSettings target) {
        copyAppearance(preset.build(), target);
    }

    /** Restores the default look; density, font, motion, particles, and HUD settings are kept. */
    public static void resetToDefault(UiSettings target) {
        apply(MONO, target);
    }

    /** The preset whose appearance equals the current one, or null for a custom mix. */
    public static Preset matching(UiSettings settings) {
        String current = fingerprint(appearanceCopy(settings));
        List<String> known = fingerprints();
        for (int i = 0; i < known.size(); i++) {
            if (Objects.equals(current, known.get(i))) {
                return ALL.get(i);
            }
        }
        return null;
    }

    /**
     * Brings a file written before 0.1.7 into the redesigned menu. Such a file has no client-colour mode: its look
     * is its own accent on glass. An untouched 0.1.6 default becomes the new monochrome default; a customised look
     * (or a preset) is kept exactly, shown translucent as it always was.
     *
     * @param refreshLegacy also move an untouched 0.1.4 preset to its refreshed values first
     * @return true when the look moved to the new default
     */
    public static boolean adoptRedesign(UiSettings settings, boolean refreshLegacy) {
        settings.style.monochrome = false;
        settings.theme.displayMode = settings.glass.blurMode == UiSettings.BlurMode.OFF
                ? UiSettings.DisplayMode.SOLID : UiSettings.DisplayMode.TRANSLUCENT;
        if (refreshLegacy) {
            upgradeLegacy(settings);
        }
        if (Objects.equals(fingerprint(appearanceCopy(settings)), fingerprint(DEFAULT.build()))) {
            apply(MONO, settings);
            settings.theme.displayMode = UiSettings.DisplayMode.SOLID;
            return true;
        }
        return false;
    }

    /**
     * Moves a look that is exactly a 0.1.4 preset to that preset's refreshed values.
     *
     * @return true when {@code settings} changed
     */
    public static boolean upgradeLegacy(UiSettings settings) {
        String current = fingerprint(appearanceCopy(settings));
        for (Preset legacy : LEGACY) {
            if (Objects.equals(current, fingerprint(legacy.build()))) {
                for (Preset preset : ALL) {
                    if (preset.id().equals(legacy.id())) {
                        apply(preset, settings);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static List<String> fingerprints() {
        List<String> known = fingerprints;
        if (known == null) {
            known = new ArrayList<>(ALL.size());
            for (Preset preset : ALL) {
                known.add(fingerprint(preset.build()));
            }
            fingerprints = known;
        }
        return known;
    }

    private static String fingerprint(UiSettings settings) {
        return settings.theme.accent + GSON.toJson(settings.style) + GSON.toJson(settings.glass);
    }

    /** Deep copy holding only the appearance subset of {@code source} (other sections at defaults). */
    static UiSettings appearanceCopy(UiSettings source) {
        UiSettings copy = new UiSettings();
        copyAppearance(source, copy);
        return copy.normalize();
    }

    static void copyAppearance(UiSettings from, UiSettings to) {
        UiSettings source = from.normalize();
        to.theme.accent = source.theme.accent;
        to.style = GSON.fromJson(GSON.toJson(source.style), UiSettings.Style.class);
        to.glass = GSON.fromJson(GSON.toJson(source.glass), UiSettings.Glass.class);
        to.normalize();
    }
}

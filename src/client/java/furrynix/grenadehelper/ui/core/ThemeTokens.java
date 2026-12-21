package furrynix.grenadehelper.ui.core;

import furrynix.grenadehelper.config.ThemePresets;
import furrynix.grenadehelper.config.UiSettings;

import java.util.List;

/**
 * Immutable snapshot of every colour token, derived from {@link UiSettings}.
 * <p>
 * The palette starts from the base mode (obsidian or paper) and the display mode (solid panels, or translucent glass
 * over the blurred world). The client colour is either monochrome (white on obsidian, ink on paper) or the player's
 * accent, and the accent scope decides which groups it reaches: background, surfaces, text and borders each fall
 * back to the neutral base colours when unchecked. Controls (switches, sliders, primary buttons) always use the
 * client colour.
 */
public final class ThemeTokens {
    private static ThemeTokens cached;
    private static int cachedRevision = Integer.MIN_VALUE;

    /** Paper base mode. */
    public final boolean light;
    /** Opaque panels without blur. */
    public final boolean solid;
    public final int scrimWorld;
    public final int scrimNoWorld;
    public final int shell;
    public final int rail;
    public final int card;
    public final int cardHover;
    public final int modal;
    public final int fieldBg;
    public final int fieldBgDisabled;
    public final int ghost;
    public final int ghostHover;
    public final int ghostPressed;
    public final int strokeDefault;
    public final int strokeHover;
    public final int divider;
    public final int textPrimary;
    public final int textSecondary;
    public final int textTertiary;
    public final int textDisabled;
    public final int success;
    public final int warning;
    public final int danger;
    public final int dangerText;
    /** HUD label plate; in-world labels sit over the game, so it stays dark in both base modes. */
    public final int hudPlate;
    public final int hudHalo = Colors.pct(0x000000, 40);
    /** Opaque shadow colour. */
    public final int shadow;
    /** Soft halo behind the shell, dialogs and the info overlay. */
    public final int ambientGlow;
    /** Line along the top edge of elevated surfaces. */
    public final int hairline;
    /** 1 px sheen just inside the top edge of cards and popovers. */
    public final int innerHighlight;
    /** Colour of the light that travels around the window border. */
    public final int beam;
    /** Background particle look after resolving AUTO against the matching preset; never AUTO. */
    public final UiSettings.ParticleStyle particles;
    public final int particleColor;
    public final int particleColor2;
    public final int accent;
    public final int accentHover;
    public final int accentPressed;
    public final int accentSoft;
    public final int accentStroke;
    public final int accentGlow;
    public final int accentText;
    public final int onAccent;
    public final int focus;
    public final int focusOuter;
    public final int frostAlpha;
    public final float specular;
    public final boolean blur;
    public final boolean compact;
    /** Client colour follows the base mode instead of the player's accent. */
    public final boolean monochrome;
    /** Gradient end colour (custom or derived from the accent by a ~40° hue shift). */
    public final int accent2;
    public final boolean gradient;
    public final boolean gradientBorder;
    private final boolean gradientAnimate;
    private final UiSettings.GradientDirection gradientDirection;
    public final int shellRadius;
    public final int cardRadius;
    public final int borderWidth;
    private final float borderStrength;
    private final int borderRgb;
    public final UiSettings.BackgroundTexture texture;
    public final int textureOpacity;
    public final int textureScale;
    public final int blurStrength;

    public ThemeTokens(UiSettings settings) {
        UiSettings.Style style = settings.style;
        this.light = settings.theme.baseMode == UiSettings.BaseMode.LIGHT;
        this.solid = settings.theme.displayMode != UiSettings.DisplayMode.TRANSLUCENT;
        this.monochrome = Boolean.TRUE.equals(style.monochrome);
        List<UiSettings.AccentScope> scope = settings.theme.accentScope;
        boolean tintBackground = !monochrome && scope.contains(UiSettings.AccentScope.BACKGROUND);
        boolean tintSurfaces = !monochrome && scope.contains(UiSettings.AccentScope.SURFACES);
        boolean tintText = !monochrome && scope.contains(UiSettings.AccentScope.TEXT);
        boolean tintBorders = !monochrome && scope.contains(UiSettings.AccentScope.BORDERS);

        int accentRaw = monochrome ? (light ? 0xFF18181B : 0xFFF4F4F5) : UiSettings.parseColor(settings.theme.accent, 0xFF4168FF);
        float[] hsl = Colors.toHsl(accentRaw);
        // Presets carry dark panel colours; on paper only their accent applies.
        Integer panelColor = light || !tintBackground ? null : optional(style.panelColor);
        Integer surfaceColor = light || !tintSurfaces ? null : optional(style.surfaceColor);
        Integer borderColor = light || !tintBorders ? null : optional(style.borderColor);
        Integer textColor = light || !tintText ? null : optional(style.textColor);

        int neutralShell = light ? 0xFFEDEDF0 : 0xFF070708;
        int neutralRail = light ? 0xFFF7F7F9 : 0xFF0B0B0D;
        int neutralCard = light ? 0xFFFFFFFF : 0xFF0E0E11;
        int neutralCardHover = light ? 0xFFF4F4F7 : 0xFF141418;
        int neutralModal = light ? 0xFFFFFFFF : 0xFF111114;
        int neutralWell = light ? 0xFFF0F0F3 : 0xFF151518;
        int neutralEdge = light ? 0x000000 : 0xFFFFFF;
        double tint = hsl[1] < 0.10F ? 0.0 : 1.0;

        int shellBase = panelColor != null ? panelColor : tintBackground ? Colors.mixRgb(neutralShell, accentRaw, 0.07 * tint) : neutralShell;
        int railBase = panelColor != null ? Colors.mix(panelColor, 0xFFFFFFFF, 0.03)
                : tintBackground ? Colors.mixRgb(neutralRail, accentRaw, 0.06 * tint) : neutralRail;
        int cardBase = surfaceColor != null ? surfaceColor : tintSurfaces ? Colors.mixRgb(neutralCard, accentRaw, 0.06 * tint) : neutralCard;
        int cardHoverBase = surfaceColor != null ? Colors.mix(surfaceColor, 0xFFFFFFFF, 0.05)
                : tintSurfaces ? Colors.mixRgb(neutralCardHover, accentRaw, 0.07 * tint) : neutralCardHover;
        int modalBase = surfaceColor != null ? Colors.mix(surfaceColor, 0xFFFFFFFF, 0.04)
                : tintSurfaces ? Colors.mixRgb(neutralModal, accentRaw, 0.05 * tint) : neutralModal;
        int wellBase = panelColor != null ? Colors.mix(panelColor, 0xFF000000, 0.30)
                : tintSurfaces ? Colors.mixRgb(neutralWell, accentRaw, 0.05 * tint) : neutralWell;

        float panelMul = settings.glass.panelOpacity / 60F;
        this.shell = solid ? shellBase | 0xFF000000 : layer(shellBase, 72, panelMul);
        this.rail = solid ? railBase | 0xFF000000 : layer(railBase, 64, panelMul);
        this.card = solid ? cardBase | 0xFF000000 : layer(cardBase, 58, panelMul);
        this.cardHover = solid ? cardHoverBase | 0xFF000000 : layer(cardHoverBase, 66, panelMul);
        this.modal = solid ? modalBase | 0xFF000000 : layer(modalBase, 90, Math.max(1F, panelMul));
        this.fieldBg = solid ? wellBase | 0xFF000000 : Colors.pct(wellBase & 0xFFFFFF, 72);
        this.fieldBgDisabled = Colors.pct(wellBase & 0xFFFFFF, solid ? 55 : 40);
        this.scrimWorld = Colors.pct(light ? 0x15151A : 0x030304, solid ? Math.max(55, settings.glass.scrimOpacity) : settings.glass.scrimOpacity);
        this.scrimNoWorld = Colors.pct(light ? 0x1B1B20 : 0x030304, 88);

        this.accent = accentRaw | 0xFF000000;
        this.accentHover = Colors.fromHsl(hsl[0], hsl[1], light && monochrome ? Math.min(hsl[2] + 0.12F, 0.92F) : Math.min(hsl[2] + 0.08F, 0.96F), 255);
        this.accentPressed = Colors.fromHsl(hsl[0], hsl[1], Math.max(hsl[2] - 0.10F, 0.06F), 255);
        this.accentSoft = Colors.pct(accent, light ? 11 : 15);
        this.accentStroke = Colors.pct(accent, monochrome ? 38 : 64);
        this.accentGlow = Colors.pct(accent, monochrome ? 10 : light ? 20 : 28);
        this.onAccent = Colors.relativeLuminance(accent) > 0.40 ? 0xFF0A0A0C : 0xFFFFFFFF;

        if (textColor != null) {
            this.textPrimary = textColor | 0xFF000000;
            this.textSecondary = Colors.mix(textPrimary, shellBase | 0xFF000000, 0.32);
            this.textTertiary = Colors.mix(textPrimary, shellBase | 0xFF000000, 0.55);
        } else if (light) {
            this.textPrimary = 0xFF131316;
            this.textSecondary = 0xFF52525B;
            this.textTertiary = 0xFF8B8B95;
        } else {
            this.textPrimary = 0xFFF4F4F5;
            this.textSecondary = 0xFFA1A1AA;
            this.textTertiary = 0xFF6E6E78;
        }
        this.textDisabled = Colors.pct(textPrimary & 0xFFFFFF, 34);
        this.accentText = tintText ? readable(accentRaw, cardBase) : textPrimary;

        this.success = light ? 0xFF0E9F6E : 0xFF3DDC97;
        this.warning = light ? 0xFFB7791F : 0xFFFFB547;
        this.danger = light ? 0xFFD92D3A : 0xFFFF5C6C;
        this.dangerText = light ? 0xFFC0222F : 0xFFFF8A95;

        int edgeRgb = borderColor != null ? borderColor & 0xFFFFFF
                : tintBorders ? Colors.mix(neutralEdge | 0xFF000000, accent, 0.35 * tint) & 0xFFFFFF : neutralEdge;
        this.ghost = Colors.pct(neutralEdge, light ? 4 : 6);
        this.ghostHover = Colors.pct(neutralEdge, light ? 7 : 10);
        this.ghostPressed = Colors.pct(neutralEdge, light ? 10 : 4);
        float borderScale = Math.min(2F, settings.glass.borderOpacity / 100F);
        this.strokeDefault = Colors.pct(edgeRgb, Math.min(40, (light ? 11 : 9) * borderScale));
        this.strokeHover = Colors.pct(edgeRgb, Math.min(60, (light ? 22 : 18) * borderScale));
        this.divider = Colors.pct(edgeRgb, light ? 9 : 7);
        this.focus = tintBorders ? Colors.pct(accent, 90) : Colors.pct(textPrimary & 0xFFFFFF, 80);
        this.focusOuter = tintBorders ? Colors.pct(accent, 25) : Colors.pct(textPrimary & 0xFFFFFF, 18);

        Integer darkPanel = optional(style.panelColor);
        int plateRgb = darkPanel != null && !monochrome ? Colors.mix(darkPanel, 0xFF000000, 0.45) & 0xFFFFFF : 0x0A0A0C;
        this.hudPlate = Colors.pct(plateRgb, 60);
        this.shadow = light ? 0xFF5B5B66 : panelColor != null ? Colors.mix(panelColor, 0xFF000000, 0.72) | 0xFF000000 : 0xFF000000;
        float glowScale = Math.max(0.25F, settings.glass.specularIntensity / 100F);
        this.ambientGlow = tintBackground && tint > 0 ? Colors.pct(accent, 12 * glowScale) : Colors.pct(neutralEdge, light ? 0 : 3 * glowScale);
        this.hairline = tintBorders ? Colors.pct(Colors.mix(accent, 0xFFFFFFFF, 0.18), 70 * glowScale) : Colors.pct(neutralEdge, (light ? 10 : 22) * glowScale);
        this.innerHighlight = light ? Colors.pct(0xFFFFFF, 70) : Colors.pct(edgeRgb, 6 * Math.min(1F, settings.glass.specularIntensity / 100F));
        this.beam = tintBorders ? Colors.mix(accent, light ? 0xFF000000 : 0xFFFFFFFF, light ? 0.10 : 0.35) | 0xFF000000
                : light ? 0xFF26262B : 0xFFFFFFFF;
        this.frostAlpha = solid ? 0 : Math.round(255 * 0.03F * settings.glass.frost / 30F);
        this.specular = settings.glass.specularIntensity / 100F;
        this.blur = !solid && settings.glass.blurMode != UiSettings.BlurMode.OFF;
        this.compact = settings.theme.density == UiSettings.Density.COMPACT;

        Integer secondary = monochrome ? null : optional(style.secondaryAccent);
        this.accent2 = secondary != null ? secondary | 0xFF000000
                : monochrome ? accent : Colors.fromHsl((hsl[0] + 0.11F) % 1F, hsl[1], hsl[2], 255);
        this.gradient = !monochrome && Boolean.TRUE.equals(style.gradient);
        this.gradientBorder = !monochrome && tintBorders && Boolean.TRUE.equals(style.gradientBorder);
        this.gradientAnimate = Boolean.TRUE.equals(style.gradientAnimate);
        this.gradientDirection = style.gradientDirection;
        this.shellRadius = settings.glass.cornerRadius;
        this.cardRadius = Math.round(8 * settings.glass.cornerRadius / 10F);
        this.borderWidth = settings.glass.borderWidth;
        this.borderStrength = settings.glass.borderOpacity / 100F * (light ? 0.75F : 1F);
        this.borderRgb = edgeRgb;
        this.texture = monochrome ? UiSettings.BackgroundTexture.NONE : style.texture;
        this.textureOpacity = style.textureOpacity;
        this.textureScale = style.textureScale;
        this.blurStrength = settings.glass.blurStrength;
        this.particles = resolveParticles(settings);
        if (monochrome) {
            this.particleColor = light ? 0xFF77777F : 0xFFFFFFFF;
            this.particleColor2 = light ? 0xFF9A9AA3 : 0xFFC9C9D1;
        } else {
            this.particleColor = Colors.mix(accent, light ? 0xFF000000 : 0xFFFFFFFF, light ? 0.10 : 0.30) | 0xFF000000;
            this.particleColor2 = (gradient ? Colors.mix(accent2, 0xFFFFFFFF, 0.20) : Colors.mix(accent, textPrimary, 0.65)) | 0xFF000000;
        }
    }

    /** Current tokens, rebuilt whenever the settings revision changes. */
    public static ThemeTokens current() {
        int revision = UiRuntime.revision();
        if (cached == null || revision != cachedRevision) {
            cached = new ThemeTokens(UiRuntime.settings());
            cachedRevision = revision;
        }
        return cached;
    }

    /** AUTO follows the preset the current look matches; a custom accent gets the neutral starfield. */
    private static UiSettings.ParticleStyle resolveParticles(UiSettings settings) {
        UiSettings.ParticleStyle chosen = settings.theme.particles;
        if (chosen != null && chosen != UiSettings.ParticleStyle.AUTO) {
            return chosen;
        }
        ThemePresets.Preset preset = ThemePresets.matching(settings);
        return preset == null ? UiSettings.ParticleStyle.STARS : preset.particles();
    }

    /** The accent moved in lightness until it reads on the given surface (contrast of at least 3:1). */
    private int readable(int color, int surface) {
        int candidate = color | 0xFF000000;
        float lightness = Colors.toHsl(candidate)[2];
        if (light) {
            while (Colors.contrast(candidate, surface | 0xFF000000) < 3.0 && lightness > 0.12F) {
                lightness -= 0.04F;
                candidate = Colors.withLightness(candidate, lightness);
            }
            return candidate | 0xFF000000;
        }
        if (lightness < 0.55F) {
            candidate = Colors.withLightness(candidate, 0.68F);
            lightness = 0.68F;
        }
        while (Colors.contrast(candidate, surface | 0xFF000000) < 3.0 && lightness < 0.95F) {
            lightness += 0.04F;
            candidate = Colors.withLightness(candidate, lightness);
        }
        return candidate | 0xFF000000;
    }

    private static int layer(int rgb, int basePercent, float multiplier) {
        float alpha = Math.max(0.10F, Math.min(0.97F, basePercent / 100F * multiplier));
        return Colors.withAlpha(rgb, Math.round(alpha * 255F));
    }

    /** Neutral overlay of the base mode: white on obsidian, ink on paper. Hover washes and wells use it. */
    public int tint(double percent) {
        return Colors.pct(light ? 0x000000 : 0xFFFFFF, light ? percent * 0.8 : percent);
    }

    /** Border tint for a surface with the given base percentage, scaled by the border settings. */
    public int specular(int basePercent) {
        return Colors.withAlpha(borderRgb, Math.round(Math.min(255F, basePercent * 2.55F * Math.max(0.6F, specular) * borderStrength)));
    }

    /** Accent gradient (primary to secondary) at the current animation phase; a flat accent when gradients are off. */
    public Gradients.Spec accentGradient() {
        if (!gradient) {
            return new Gradients.Spec(accent, accent, UiSettings.GradientDirection.HORIZONTAL, 0F);
        }
        return new Gradients.Spec(accent, accent2, gradientDirection, animationShift());
    }

    /** Small oscillating offset (±0.18) for the optional gradient animation; 0 with reduced motion. */
    public float animationShift() {
        if (!gradientAnimate || AnimClock.reduceMotion()) {
            return 0F;
        }
        return 0.18F * (float) Math.sin(AnimClock.now() / 1600.0);
    }

    public boolean animated() {
        return gradientAnimate && !AnimClock.reduceMotion();
    }

    private static Integer optional(String hex) {
        return hex == null || !UiSettings.isValidHex(hex) ? null : UiSettings.parseColor(hex, 0xFF000000) | 0xFF000000;
    }
}

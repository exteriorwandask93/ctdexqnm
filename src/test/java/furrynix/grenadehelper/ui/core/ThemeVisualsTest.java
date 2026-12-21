package furrynix.grenadehelper.ui.core;

import furrynix.grenadehelper.config.ThemePresets;
import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless look checks for every built-in theme: legibility, depth tokens, particles and reduced motion. */
class ThemeVisualsTest {
    @AfterEach
    void restore() {
        AnimClock.setReduceMotion(false);
    }

    private static int opaque(int argb) {
        return argb | 0xFF000000;
    }

    @Test
    void textStaysLegibleOnEveryThemeSurface() {
        for (ThemePresets.Preset preset : ThemePresets.ALL) {
            ThemeTokens t = new ThemeTokens(preset.build());
            for (int surface : new int[]{opaque(t.shell), opaque(t.card), opaque(t.modal)}) {
                String where = preset.id() + " on #" + Integer.toHexString(surface);
                assertTrue(Colors.contrast(t.textPrimary, surface) >= 7.0, where + " primary " + Colors.contrast(t.textPrimary, surface));
                assertTrue(Colors.contrast(t.textSecondary, surface) >= 4.5,
                        where + " secondary " + Colors.contrast(t.textSecondary, surface));
                assertTrue(Colors.contrast(t.textTertiary, surface) >= 3.0, where + " tertiary " + Colors.contrast(t.textTertiary, surface));
                assertTrue(Colors.contrast(t.accentText, surface) >= 3.0, where + " accent text " + Colors.contrast(t.accentText, surface));
            }
            assertTrue(Colors.contrast(t.accent, opaque(t.shell)) >= 3.0, preset.id() + " accent stands out from the panel");
        }
    }

    @Test
    void everyThemeHasItsOwnPaletteAndDepthTokens() {
        Set<Integer> accents = new HashSet<>();
        Set<Integer> shells = new HashSet<>();
        for (ThemePresets.Preset preset : ThemePresets.ALL) {
            ThemeTokens t = new ThemeTokens(preset.build());
            assertTrue(accents.add(t.accent), preset.id() + " accent is unique");
            assertTrue(shells.add(Colors.rgb(t.shell)), preset.id() + " panel colour is unique");

            assertEquals(0xFF, Colors.alpha(t.shadow), preset.id() + " shadow colour is opaque; callers set its strength");
            assertTrue(Colors.relativeLuminance(t.shadow) < 0.02, preset.id() + " shadow stays dark");
            // The monochrome default is flat: only a trace of halo. Tinted looks glow in their accent.
            assertTrue(Colors.alpha(t.ambientGlow) < 80 && (t.monochrome || Colors.alpha(t.ambientGlow) > 8), preset.id() + " subtle glow");
            assertTrue(Colors.alpha(t.hairline) > (t.monochrome ? 40 : 100), preset.id() + " hairline is visible");
            assertTrue(Colors.alpha(t.innerHighlight) > 0 && Colors.alpha(t.innerHighlight) < 40, preset.id() + " inner highlight");
            // Solid display mode makes every surface opaque; on glass, dialogs are denser than cards.
            assertTrue(t.solid ? Colors.alpha(t.card) == 0xFF && Colors.alpha(t.modal) == 0xFF
                    : Colors.alpha(t.card) > 0 && Colors.alpha(t.modal) > Colors.alpha(t.card), preset.id() + " dialogs are denser than cards");
            assertNotEquals(Colors.rgb(t.card), Colors.rgb(t.shell), preset.id() + " cards separate from the shell");
            assertTrue(Colors.alpha(t.hudPlate) > 100, preset.id() + " HUD plate keeps labels readable");
        }
    }

    @Test
    void defaultThemeIsSolidMonochromeObsidian() {
        ThemeTokens t = new ThemeTokens(new UiSettings().normalize());
        assertTrue(t.monochrome && t.solid && !t.light);
        assertEquals(0xFF, Colors.alpha(t.shell), "solid panels are opaque");
        assertTrue(Colors.relativeLuminance(t.shell) < 0.02, "obsidian window");
        float[] accent = Colors.toHsl(t.accent);
        assertTrue(accent[1] < 0.05F, "no accent hue in the monochrome default");
        assertEquals(0xFFFFFF, Colors.rgb(t.strokeDefault), "hairlines are neutral");
        assertTrue(Colors.alpha(t.strokeHover) > Colors.alpha(t.strokeDefault));
        assertEquals(0xFFF4F4F5, t.textPrimary);
        assertEquals(UiSettings.ParticleStyle.STARS, t.particles, "a starfield drifts behind the cards");
        assertFalse(t.gradient);
    }

    @Test
    void lightBaseModeFlipsSurfacesAndKeepsTextLegible() {
        UiSettings s = new UiSettings().normalize();
        s.theme.baseMode = UiSettings.BaseMode.LIGHT;
        ThemeTokens t = new ThemeTokens(s.normalize());
        assertTrue(t.light);
        assertTrue(Colors.relativeLuminance(t.shell) > 0.7, "light window");
        assertTrue(Colors.contrast(t.textPrimary, t.shell | 0xFF000000) >= 7.0);
        assertTrue(Colors.contrast(t.textSecondary, t.card | 0xFF000000) >= 4.5);
        assertEquals(0x000000, Colors.rgb(t.strokeDefault), "hairlines turn dark on a light base");
    }

    @Test
    void liquidGlassPresetKeepsItsBlueAccentOnTranslucentGlass() {
        UiSettings s = new UiSettings().normalize();
        ThemePresets.apply(ThemePresets.DEFAULT, s);
        s.theme.displayMode = UiSettings.DisplayMode.TRANSLUCENT;
        ThemeTokens t = new ThemeTokens(s.normalize());
        assertEquals(0xFF4168FF, t.accent);
        assertFalse(t.monochrome || t.solid);
        assertTrue(Colors.alpha(t.shell) < 0xFF, "translucent panels let the blurred world through");
    }

    @Test
    void borderAndPanelColoursCarryIntoStrokesWellsAndTheHud() {
        UiSettings s = new UiSettings().normalize();
        s.style.monochrome = false;
        s.style.borderColor = "#5CC8FF";
        s.style.panelColor = "#0A1A2E";
        ThemeTokens t = new ThemeTokens(s.normalize());
        assertEquals(0x5CC8FF, Colors.rgb(t.strokeDefault));
        assertEquals(0x5CC8FF, Colors.rgb(t.divider));
        assertNotEquals(0x0A0E15, Colors.rgb(t.fieldBg));
        assertNotEquals(0x0A0A0C, Colors.rgb(t.hudPlate), "HUD plates pick up the panel hue like the menu wells");
        assertNotEquals(0x000000, Colors.rgb(t.shadow), "shadows pick up the panel hue");
    }

    @Test
    void autoParticlesFollowThePresetAndAnExplicitChoiceWins() {
        for (ThemePresets.Preset preset : ThemePresets.ALL) {
            UiSettings s = preset.build();
            assertEquals(UiSettings.ParticleStyle.AUTO, s.theme.particles);
            assertEquals(preset.particles(), new ThemeTokens(s).particles, preset.id());

            s.theme.particles = UiSettings.ParticleStyle.OFF;
            assertEquals(UiSettings.ParticleStyle.OFF, new ThemeTokens(s).particles, preset.id());
            s.theme.particles = UiSettings.ParticleStyle.SNOW;
            assertEquals(UiSettings.ParticleStyle.SNOW, new ThemeTokens(s).particles, preset.id());

            ThemeTokens t = new ThemeTokens(preset.build());
            assertEquals(0xFF, Colors.alpha(t.particleColor), preset.id());
            assertTrue(Colors.relativeLuminance(t.particleColor) > 0.18, preset.id() + " particles read on the dark backdrop");
        }
        UiSettings custom = new UiSettings().normalize();
        custom.style.monochrome = false;
        custom.theme.accent = "#123456";
        assertEquals(UiSettings.ParticleStyle.STARS, new ThemeTokens(custom.normalize()).particles, "a custom accent keeps the default starfield");
    }

    @Test
    void reducedMotionFreezesGradientsAndHidesParticlesOnEveryTheme() {
        for (ThemePresets.Preset preset : ThemePresets.ALL) {
            UiSettings s = preset.build();
            ThemeTokens t = new ThemeTokens(s);

            AnimClock.setReduceMotion(false);
            assertTrue(ParticleField.visible(t.particles, AnimClock.reduceMotion()), preset.id());
            assertEquals(Boolean.TRUE.equals(s.style.gradientAnimate), t.animated(), preset.id());

            AnimClock.setReduceMotion(true);
            assertFalse(ParticleField.visible(t.particles, AnimClock.reduceMotion()), preset.id());
            assertFalse(t.animated(), preset.id());
            assertEquals(0F, t.animationShift(), preset.id());
            assertEquals(0F, t.accentGradient().shift(), preset.id());
        }
    }
}

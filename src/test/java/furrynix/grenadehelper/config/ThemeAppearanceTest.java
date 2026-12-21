package furrynix.grenadehelper.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemeAppearanceTest {
    @TempDir
    Path dir;

    /** A 0.1.1-era ui.json: none of the 0.1.2 sections or glass fields exist. */
    private static final String LEGACY_UI_JSON = """
            {
              "schemaVersion": 3,
              "theme": {"accent": "#FF6B3D", "density": "COMPACT", "customFont": true, "reduceMotion": false, "lastTab": "HUD"},
              "glass": {"blurMode": "MINECRAFT", "panelOpacity": 75, "specularIntensity": 100, "frost": 30, "scrimOpacity": 45},
              "futureSection": {"keep": 1}
            }
            """;

    @Test
    void legacyUiJsonLoadsWithOriginalLookDefaults() throws Exception {
        Path file = dir.resolve("ui.json");
        Files.writeString(file, LEGACY_UI_JSON, StandardCharsets.UTF_8);
        UiSettingsStore store = new UiSettingsStore(file, () -> 0L);
        store.load();
        UiSettings s = store.settings();

        assertEquals("#FF6B3D", s.theme.accent);
        assertEquals(75, s.glass.panelOpacity);
        assertNull(s.style.secondaryAccent);
        assertNull(s.style.panelColor);
        assertNull(s.style.surfaceColor);
        assertNull(s.style.borderColor);
        assertNull(s.style.textColor);
        assertFalse(s.style.gradient);
        assertEquals(UiSettings.BackgroundTexture.NONE, s.style.texture);
        assertEquals(0, s.glass.blurStrength, "0 = follow Minecraft's own blur setting");
        assertEquals(10, s.glass.cornerRadius);
        assertEquals(1, s.glass.borderWidth);
        assertEquals(100, s.glass.borderOpacity);

        // Saving keeps unknown keys and writes the new optional sections.
        store.markDirty();
        store.flush();
        JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertTrue(saved.has("futureSection"));
        assertTrue(saved.getAsJsonObject("style").has("texture"));
        assertFalse(saved.getAsJsonObject("style").has("panelColor"), "unset colours are omitted, not written as null");
        assertEquals(75, saved.getAsJsonObject("glass").get("panelOpacity").getAsInt());
    }

    @Test
    void invalidNewValuesAreClampedOrDropped() {
        UiSettings s = new UiSettings();
        s.style = null;
        s.glass.cornerRadius = 99;
        s.glass.borderWidth = -4;
        s.glass.borderOpacity = 900;
        s.glass.blurStrength = 42;
        s.normalize();
        assertEquals(10, s.glass.cornerRadius);
        assertEquals(0, s.glass.borderWidth);
        assertEquals(200, s.glass.borderOpacity);
        assertEquals(10, s.glass.blurStrength);
        assertEquals(35, s.style.textureOpacity);

        s.style.panelColor = "not-a-colour";
        s.style.textColor = "abc";
        s.style.textureScale = 5;
        s.normalize();
        assertNull(s.style.panelColor);
        assertEquals("#AABBCC", s.style.textColor);
        assertEquals(50, s.style.textureScale);
    }

    @Test
    void themeCodeRoundTripsAppearanceOnly() throws Exception {
        UiSettings source = new UiSettings().normalize();
        ThemePresets.apply(ThemePresets.ALL.get(2), source);
        source.style.textureScale = 150;
        source.glass.cornerRadius = 3;
        source.theme.density = UiSettings.Density.COMPACT;

        String code = ThemeCode.encode(source);
        assertTrue(code.startsWith("FCT1."), code);
        assertEquals(ThemeCode.decode(code).theme.accent, ThemeCode.decode(code.replace("FCT1.", "GHT1.")).theme.accent);
        assertTrue(code.length() < 600, "codes stay compact: " + code.length());

        UiSettings target = new UiSettings().normalize();
        target.hud.overlay.offsetX = 42;
        ThemeCode.apply(ThemeCode.decode("  " + code + "\n"), target);
        assertEquals(source.theme.accent, target.theme.accent);
        assertEquals(source.style.panelColor, target.style.panelColor);
        assertEquals(source.style.texture, target.style.texture);
        assertEquals(150, target.style.textureScale);
        assertEquals(3, target.glass.cornerRadius);
        assertEquals(UiSettings.Density.COMFORTABLE, target.theme.density, "density is personal, never shared");
        assertEquals(42, target.hud.overlay.offsetX, "HUD position is untouched");
    }

    @Test
    void themeCodeValidationRejectsBadInput() {
        String good = ThemeCode.encode(new UiSettings().normalize());
        assertError(ThemeCode.Error.EMPTY, "   ");
        assertError(ThemeCode.Error.FORMAT, "hello world");
        assertError(ThemeCode.Error.VERSION, good.replace("FCT1.", "FCT9."));
        String body = good.substring(5, good.lastIndexOf('.'));
        String flipped = (body.charAt(0) == 'A' ? 'B' : 'A') + body.substring(1);
        assertError(ThemeCode.Error.CHECKSUM, "FCT1." + flipped + good.substring(good.lastIndexOf('.')));
        String notDeflate = Base64.getUrlEncoder().withoutPadding().encodeToString("plain text, not deflate".getBytes(StandardCharsets.UTF_8));
        assertError(ThemeCode.Error.PAYLOAD, "FCT1." + notDeflate + "." + crc(notDeflate));
        assertError(ThemeCode.Error.FORMAT, "FCT1." + "A".repeat(5000) + ".00000000");
    }

    @Test
    void decodedValuesAreClamped() throws Exception {
        UiSettings settings = new UiSettings().normalize();
        settings.glass.cornerRadius = 4;
        String code = ThemeCode.encode(settings);
        UiSettings decoded = ThemeCode.decode(code);
        assertEquals(4, decoded.glass.cornerRadius);
        assertEquals(UiSettings.BackgroundTexture.NONE, decoded.style.texture);
    }

    @Test
    void presetsAreDistinctAndDefaultIsMonochrome() {
        UiSettings fresh = new UiSettings().normalize();
        assertSame(ThemePresets.MONO, ThemePresets.matching(fresh));
        assertTrue(fresh.style.monochrome);
        assertEquals(9, ThemePresets.ALL.size(), "monochrome, six refreshed presets, Aurora and Glacier");

        UiSettings s = new UiSettings().normalize();
        s.theme.reduceMotion = true;
        for (ThemePresets.Preset preset : ThemePresets.ALL) {
            ThemePresets.apply(preset, s);
            assertSame(preset, ThemePresets.matching(s), preset.id());
            assertTrue(s.theme.reduceMotion, "presets keep personal preferences");
        }
        ThemePresets.resetToDefault(s);
        assertSame(ThemePresets.MONO, ThemePresets.matching(s));
        assertEquals(fresh.theme.accent, s.theme.accent);
        assertNotEquals(null, ThemePresets.matching(s));
    }

    @Test
    void untouchedLegacyPresetMovesToItsRefreshedValues() throws Exception {
        Path file = dir.resolve("ui.json");
        // Exactly the 0.1.4 "midnight" preset, as that version wrote it.
        Files.writeString(file, """
                {
                  "schemaVersion": 3,
                  "theme": {"accent": "#7C5CFF", "density": "COMPACT", "reduceMotion": true},
                  "glass": {"blurMode": "MINECRAFT", "panelOpacity": 72, "specularIntensity": 100, "frost": 30, "scrimOpacity": 45,
                            "blurStrength": 0, "cornerRadius": 10, "borderWidth": 1, "borderOpacity": 100},
                  "style": {"secondaryAccent": "#00B3FF", "panelColor": "#0C0E1C", "gradient": true, "gradientDirection": "DIAGONAL",
                            "gradientAnimate": false, "gradientBorder": true, "texture": "MESH", "textureOpacity": 40, "textureScale": 100}
                }
                """, StandardCharsets.UTF_8);
        UiSettingsStore store = new UiSettingsStore(file, () -> 0L);
        store.load();
        UiSettings s = store.settings();

        ThemePresets.Preset midnight = ThemePresets.ALL.stream().filter(preset -> preset.id().equals("midnight")).findFirst().orElseThrow();
        assertSame(midnight, ThemePresets.matching(s), "the refreshed preset is selected");
        assertEquals(midnight.build().theme.accent, s.theme.accent);
        assertEquals(UiSettings.Density.COMPACT, s.theme.density, "personal preferences are kept");
        assertTrue(s.theme.reduceMotion);
    }

    @Test
    void customisedLegacyLookAndCurrentFilesAreLeftAlone() throws Exception {
        Path file = dir.resolve("ui.json");
        // 0.1.4 "midnight" with one value changed by the player: no longer a built-in look.
        String custom = """
                {
                  "schemaVersion": %d,
                  "theme": {"accent": "#7C5CFF"},
                  "glass": {"panelOpacity": %d},
                  "style": {"secondaryAccent": "#00B3FF", "panelColor": "#0C0E1C", "gradient": true, "gradientDirection": "DIAGONAL",
                            "gradientBorder": true, "texture": "MESH", "textureOpacity": 40}
                }
                """;
        Files.writeString(file, custom.formatted(3, 90), StandardCharsets.UTF_8);
        UiSettingsStore store = new UiSettingsStore(file, () -> 0L);
        store.load();
        assertEquals("#7C5CFF", store.settings().theme.accent);
        assertEquals(90, store.settings().glass.panelOpacity);
        assertNull(ThemePresets.matching(store.settings()), "a custom mix stays custom");

        // The same old values in a file already written by 0.1.5 were chosen on purpose (e.g. pasted theme code).
        Files.writeString(file, custom.formatted(UiSettings.SCHEMA_VERSION, 72), StandardCharsets.UTF_8);
        store.load();
        assertEquals("#7C5CFF", store.settings().theme.accent);
        assertEquals("#0C0E1C", store.settings().style.panelColor);
    }

    @Test
    void particlesArePersonalAndFollowThePresetOnlyWhileAuto() throws Exception {
        UiSettings s = new UiSettings().normalize();
        s.theme.particles = UiSettings.ParticleStyle.SNOW;
        for (ThemePresets.Preset preset : ThemePresets.ALL) {
            ThemePresets.apply(preset, s);
            assertEquals(UiSettings.ParticleStyle.SNOW, s.theme.particles, "presets never change the particle choice");
            assertTrue(preset.particles() != UiSettings.ParticleStyle.AUTO && preset.particles() != UiSettings.ParticleStyle.OFF,
                    preset.id() + " names a concrete particle look");
        }
        UiSettings target = new UiSettings().normalize();
        ThemeCode.apply(ThemeCode.decode(ThemeCode.encode(s)), target);
        assertEquals(UiSettings.ParticleStyle.AUTO, target.theme.particles, "theme codes carry the look, not the particles");
        assertSame(ThemePresets.ALL.get(ThemePresets.ALL.size() - 1), ThemePresets.matching(target));
    }

    private static void assertError(ThemeCode.Error expected, String code) {
        ThemeCode.InvalidCodeException exception = assertThrows(ThemeCode.InvalidCodeException.class, () -> ThemeCode.decode(code));
        assertEquals(expected, exception.error(), code.length() > 60 ? code.substring(0, 60) : code);
    }

    private static String crc(String body) {
        CRC32 crc = new CRC32();
        crc.update(body.getBytes(StandardCharsets.US_ASCII));
        return String.format("%08X", crc.getValue());
    }
}

package furrynix.grenadehelper.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Schema v7: the {@code visuals} section defaults to "nothing changes", survives round trips and tolerates bad input. */
class VisualsSettingsTest {
    @TempDir
    Path dir;

    private final AtomicLong clock = new AtomicLong(1_000L);

    private UiSettingsStore store() {
        return new UiSettingsStore(dir.resolve("ui.json"), clock::get);
    }

    private static void assertNothingOverridden(UiSettings.Visuals visuals) {
        assertEquals(UiSettings.SkyPreset.SERVER, visuals.sky);
        assertEquals(UiSettings.TimeMode.SERVER, visuals.timeMode);
        assertEquals(UiSettings.WeatherMode.SERVER, visuals.weather);
        assertFalse(visuals.lighting.enabled, "world lighting is opt-in");
    }

    @Test
    void v6PreservesFontOptOutAndVisualsWithoutEnablingNewEffects() throws Exception {
        Files.writeString(dir.resolve("ui.json"), """
                {"schemaVersion":6,"theme":{"customFont":false,"favorites":["sky"]},
                 "visuals":{"sky":"AURORA_NIGHT","lighting":{"enabled":true}},
                 "hud":{"overlay":{"offsetX":42}}}
                """);
        UiSettingsStore store = store();
        store.load();
        UiSettings s = store.settings();
        assertEquals(7, s.schemaVersion);
        assertEquals(UiSettings.FontFace.VANILLA, s.theme.font);
        assertTrue(s.theme.favorites.contains("sky"));
        assertEquals(42, s.hud.overlay.offsetX);
        assertEquals(UiSettings.SkyPreset.AURORA_NIGHT, s.visuals.sky);
        assertTrue(s.visuals.lighting.enabled);
        assertEquals(100, s.visuals.skySpeed);
        assertFalse(s.visuals.jump.enabled);
        assertFalse(s.visuals.outline.enabled);
        assertFalse(s.visuals.particles.enabled);
        assertFalse(s.hud.music.enabled);
        assertTrue(s.hud.music.centered);
    }

    @Test
    void v7RoundTripsEffectsAndMusicAnchor() {
        UiSettingsStore store = store();
        store.load();
        UiSettings settings = store.settings();
        settings.theme.font = UiSettings.FontFace.ONEST;
        settings.visuals.sky = UiSettings.SkyPreset.ASTRAL_RIFT;
        settings.visuals.skySpeed = 150;
        settings.visuals.jump.enabled = true;
        settings.visuals.jump.style = UiSettings.JumpStyle.DOUBLE;
        settings.visuals.particles.colorMode = UiSettings.EffectColor.RAINBOW;
        settings.visuals.outline.colorMode = UiSettings.EffectColor.GRADIENT;
        settings.hud.music.centered = false;
        settings.hud.music.offsetX = 74;
        settings.hud.music.anchorRight = true;
        store.markDirty();
        store.flush();

        UiSettingsStore copy = store();
        copy.load();
        UiSettings saved = copy.settings();
        assertEquals(UiSettings.FontFace.ONEST, saved.theme.font);
        assertEquals(UiSettings.SkyPreset.ASTRAL_RIFT, saved.visuals.sky);
        assertEquals(150, saved.visuals.skySpeed);
        assertTrue(saved.visuals.jump.enabled);
        assertEquals(UiSettings.JumpStyle.DOUBLE, saved.visuals.jump.style);
        assertEquals(UiSettings.EffectColor.RAINBOW, saved.visuals.particles.colorMode);
        assertEquals(UiSettings.EffectColor.GRADIENT, saved.visuals.outline.colorMode);
        assertFalse(saved.hud.music.centered);
        assertTrue(saved.hud.music.anchorRight);
        assertEquals(74, saved.hud.music.offsetX);
    }

    @Test
    void v7BoundsAndInvalidModes() {
        UiSettings s = new UiSettings();
        s.visuals.skySpeed = 500;
        s.visuals.jump.colorMode = UiSettings.EffectColor.GRADIENT;
        s.visuals.jump.duration = 1;
        s.visuals.particles.speed = -100;
        s.visuals.particles.count = 500;
        s.visuals.outline.thickness = 20;
        s.visuals.outline.color = "invalid";
        s.hud.music = null;
        s.normalize();
        assertEquals(250, s.visuals.skySpeed);
        assertEquals(UiSettings.EffectColor.ACCENT, s.visuals.jump.colorMode);
        assertEquals(300, s.visuals.jump.duration);
        assertEquals(20, s.visuals.particles.speed);
        assertEquals(250, s.visuals.particles.count);
        assertEquals(4, s.visuals.outline.thickness);
        assertEquals("#66DDFF", s.visuals.outline.color);
        assertNotNull(s.hud.music);
    }

    @Test
    void schemaIsVersionSeven() {
        assertEquals(7, UiSettings.SCHEMA_VERSION);
        UiSettings fresh = new UiSettings().normalize();
        assertEquals(7, fresh.schemaVersion);
        assertEquals(100, fresh.visuals.lighting.saturation, "saturation starts neutral");
        assertEquals(UiSettings.Section.ALL, fresh.theme.lastSection);
        assertNothingOverridden(fresh.visuals);
        assertTrue(fresh.visuals.fogSync);
        assertEquals(6000, fresh.visuals.timeTicks);
        assertEquals(UiSettings.LightingPreset.DEFAULT, fresh.visuals.lighting.preset);
    }

    @Test
    void aV4FileKeepsItsLookAndGainsDisabledVisuals() throws Exception {
        Path file = dir.resolve("ui.json");
        Files.writeString(file, """
                {"schemaVersion":4,
                 "theme":{"accent":"#20C997","reduceMotion":true,"lastTab":"HUD","particles":"SNOW"},
                 "glass":{"panelOpacity":72},
                 "hud":{"overlay":{"offsetX":40,"anchorRight":true}},
                 "afk":{"enabled":true},
                 "customKey":{"kept":1}}
                """, StandardCharsets.UTF_8);
        UiSettingsStore store = store();
        store.load();
        UiSettings s = store.settings();
        assertNull(store.lastBackup(), "a v4 file is not treated as corrupt");
        assertEquals(7, s.schemaVersion);
        assertNothingOverridden(s.visuals);

        assertEquals("#20C997", s.theme.accent);
        assertTrue(s.theme.reduceMotion);
        assertEquals(UiSettings.Section.HUD, s.theme.lastSection, "the last tab becomes the sidebar destination");
        assertFalse(s.style.monochrome, "a customised look keeps its accent");
        assertEquals(100, s.visuals.lighting.saturation);
        assertEquals(UiSettings.ParticleStyle.SNOW, s.theme.particles);
        assertEquals(72, s.glass.panelOpacity);
        assertEquals(40, s.hud.overlay.offsetX);
        assertTrue(s.hud.overlay.anchorRight);
        assertTrue(s.afk.enabled);

        // Loading alone never rewrites the file; the first change writes v5 and keeps unknown keys.
        assertEquals(4, JsonParser.parseString(Files.readString(file)).getAsJsonObject().get("schemaVersion").getAsInt());
        s.visuals.sky = UiSettings.SkyPreset.AURORA_NIGHT;
        store.markDirty();
        store.flush();
        JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals(7, saved.get("schemaVersion").getAsInt());
        assertEquals("AURORA_NIGHT", saved.getAsJsonObject("visuals").get("sky").getAsString());
        assertEquals(1, saved.getAsJsonObject("customKey").get("kept").getAsInt());
        assertEquals("#20C997", saved.getAsJsonObject("theme").get("accent").getAsString());
    }

    @Test
    void olderSchemasMigrateStraightToV7() throws Exception {
        for (int version = 1; version <= 3; version++) {
            Files.writeString(dir.resolve("ui.json"), "{\"schemaVersion\":" + version + ",\"theme\":{\"accent\":\"#123456\"}}");
            UiSettingsStore store = store();
            store.load();
            assertEquals(7, store.settings().schemaVersion, "v" + version);
            assertNothingOverridden(store.settings().visuals);
            assertEquals("#123456", store.settings().theme.accent);
        }
    }

    @Test
    void visualsRoundTripThroughTheFile() throws Exception {
        UiSettingsStore store = store();
        store.load();
        UiSettings.Visuals v = store.settings().visuals;
        v.sky = UiSettings.SkyPreset.CRIMSON_SUNSET;
        v.timeMode = UiSettings.TimeMode.CUSTOM;
        v.timeTicks = 13_250;
        v.weather = UiSettings.WeatherMode.CLEAR;
        v.fogSync = false;
        v.lighting.enabled = true;
        v.lighting.preset = UiSettings.LightingPreset.DEEP_SHADOW;
        v.lighting.contrast = 65;
        v.lighting.shadowDepth = 80;
        v.lighting.modelShading = 70;
        store.settings().theme.lastSection = UiSettings.Section.VISUALS;
        store.markDirty();
        store.flush();

        UiSettingsStore reloaded = store();
        reloaded.load();
        UiSettings.Visuals r = reloaded.settings().visuals;
        assertEquals(UiSettings.SkyPreset.CRIMSON_SUNSET, r.sky);
        assertEquals(UiSettings.TimeMode.CUSTOM, r.timeMode);
        assertEquals(13_250, r.timeTicks);
        assertEquals(UiSettings.WeatherMode.CLEAR, r.weather);
        assertFalse(r.fogSync);
        assertTrue(r.lighting.enabled);
        assertEquals(UiSettings.LightingPreset.DEEP_SHADOW, r.lighting.preset);
        assertEquals(65, r.lighting.contrast);
        assertEquals(80, r.lighting.shadowDepth);
        assertEquals(70, r.lighting.modelShading);
        assertEquals(UiSettings.Section.VISUALS, reloaded.settings().theme.lastSection);
    }

    @Test
    void brokenVisualsFallBackToSafeDefaults() throws Exception {
        Files.writeString(dir.resolve("ui.json"), """
                {"schemaVersion":5,
                 "visuals":{"sky":"DISCO","timeMode":"TEATIME","timeTicks":999999,"weather":null,"fogSync":null,
                            "lighting":{"enabled":null,"preset":"NEON","contrast":400,"shadowDepth":-20,"modelShading":null}}}
                """, StandardCharsets.UTF_8);
        UiSettingsStore store = store();
        store.load();
        UiSettings.Visuals v = store.settings().visuals;
        assertNull(store.lastBackup());
        assertNothingOverridden(v);
        assertEquals(23_999, v.timeTicks, "time is clamped into the day");
        assertTrue(v.fogSync);
        assertEquals(UiSettings.LightingPreset.DEFAULT, v.lighting.preset);
        assertEquals(100, v.lighting.contrast);
        assertEquals(0, v.lighting.shadowDepth);
        assertEquals(30, v.lighting.modelShading);

        Files.writeString(dir.resolve("ui.json"), "{\"schemaVersion\":5,\"visuals\":{\"lighting\":null}}");
        store.load();
        assertNotNull(store.settings().visuals.lighting);
        Files.writeString(dir.resolve("ui.json"), "{\"schemaVersion\":5,\"visuals\":null}");
        store.load();
        assertNothingOverridden(store.settings().visuals);
    }

    @Test
    void everyVisualsOptionIsLocalizedInBothLanguages() throws Exception {
        for (String language : new String[] {"en_us", "ru_ru"}) {
            JsonObject lang;
            try (InputStream stream = VisualsSettingsTest.class.getResourceAsStream("/assets/furrynixclient/lang/" + language + ".json")) {
                assertNotNull(stream, language);
                lang = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            }
            Stream.Builder<String> keys = Stream.builder();
            keys.add("fc.ui.module.sky");
            keys.add("fc.ui.module.lighting");
            for (UiSettings.Section section : UiSettings.Section.values()) {
                keys.add("fc.ui.section." + section.name().toLowerCase(Locale.ROOT));
            }
            for (UiSettings.SkyPreset sky : UiSettings.SkyPreset.values()) {
                keys.add("fc.ui.visuals.sky." + sky.name().toLowerCase(Locale.ROOT));
            }
            for (UiSettings.TimeMode mode : UiSettings.TimeMode.values()) {
                if (mode != UiSettings.TimeMode.CUSTOM) {
                    keys.add("fc.ui.visuals.time." + mode.name().toLowerCase(Locale.ROOT));
                }
            }
            for (UiSettings.WeatherMode mode : UiSettings.WeatherMode.values()) {
                keys.add("fc.ui.visuals.weather." + mode.name().toLowerCase(Locale.ROOT));
            }
            for (UiSettings.LightingPreset preset : UiSettings.LightingPreset.values()) {
                if (preset != UiSettings.LightingPreset.CUSTOM) {
                    keys.add("fc.ui.visuals.preset." + preset.name().toLowerCase(Locale.ROOT));
                }
            }
            for (String key : new String[] {"sky", "time", "time_exact", "weather", "fog_sync", "sky_note",
                    "note_shaders", "note_reduced", "note_unavailable", "lighting_preset", "saturation", "contrast",
                    "shadow_depth", "model_shading", "lighting_reset", "lighting_note"}) {
                keys.add("fc.ui.visuals." + key);
            }
            keys.add("fc.ui.toast.lighting_reset");
            keys.build().forEach(key -> {
                assertTrue(lang.has(key), language + " is missing " + key);
                assertFalse(lang.get(key).getAsString().isBlank(), language + " has an empty " + key);
            });
        }
        // The Russian file is really translated, not a copy of the English one.
        JsonObject en = lang("en_us");
        JsonObject ru = lang("ru_ru");
        long translated = ru.keySet().stream().filter(key -> key.startsWith("fc.ui.visuals."))
                .filter(key -> !ru.get(key).getAsString().equals(en.get(key).getAsString())).count();
        assertEquals(en.keySet().stream().filter(key -> key.startsWith("fc.ui.visuals.")).count(), translated);
        assertEquals(en.keySet(), ru.keySet(), "both languages define the same keys");
    }

    private static JsonObject lang(String language) throws Exception {
        try (InputStream stream = VisualsSettingsTest.class.getResourceAsStream("/assets/furrynixclient/lang/" + language + ".json")) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}

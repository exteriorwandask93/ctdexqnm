package furrynix.grenadehelper.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiSettingsStoreTest {
    @TempDir
    Path dir;

    private final AtomicLong clock = new AtomicLong(1_000L);

    private UiSettingsStore store() {
        return new UiSettingsStore(dir.resolve("ui.json"), clock::get);
    }

    @Test
    void antiAfkAndParticlesDefaultSafelyAndPersist() throws Exception {
        Path file = dir.resolve("ui.json");
        // A 0.1.4 file has neither section.
        Files.writeString(file, "{\"schemaVersion\":3,\"theme\":{\"accent\":\"#20C997\",\"reduceMotion\":true}}");
        UiSettingsStore store = store();
        store.load();
        UiSettings s = store.settings();
        assertFalse(s.afk.enabled, "Anti-AFK is opt-in");
        assertEquals(UiSettings.ParticleStyle.AUTO, s.theme.particles);
        assertTrue(s.theme.reduceMotion, "existing preferences are kept");
        assertEquals("#20C997", s.theme.accent);
        assertNull(store.lastBackup());

        s.afk.enabled = true;
        s.theme.particles = UiSettings.ParticleStyle.SNOW;
        store.markDirty();
        store.flush();
        JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertTrue(saved.getAsJsonObject("afk").get("enabled").getAsBoolean());
        assertEquals("SNOW", saved.getAsJsonObject("theme").get("particles").getAsString());

        UiSettingsStore reloaded = store();
        reloaded.load();
        assertTrue(reloaded.settings().afk.enabled);
        assertEquals(UiSettings.ParticleStyle.SNOW, reloaded.settings().theme.particles);

        // Broken values fall back instead of corrupting the file.
        Files.writeString(file, "{\"afk\":{\"enabled\":null},\"theme\":{\"particles\":\"CONFETTI\"}}");
        UiSettingsStore tolerant = store();
        tolerant.load();
        assertFalse(tolerant.settings().afk.enabled);
        assertEquals(UiSettings.ParticleStyle.AUTO, tolerant.settings().theme.particles);
    }

    @Test
    void missingFileYieldsDefaults() {
        UiSettingsStore store = store();
        store.load();
        UiSettings s = store.settings();
        assertEquals("#4168FF", s.theme.accent);
        assertEquals(60, s.glass.panelOpacity);
        assertFalse(Files.exists(dir.resolve("ui.json")), "loading never writes");
    }

    @Test
    void clampsOutOfRangeValuesAndFixesColors() throws Exception {
        Files.writeString(dir.resolve("ui.json"), """
                {"theme":{"accent":"not-a-color","density":"HUGE"},
                 "glass":{"panelOpacity":5,"frost":500,"scrimOpacity":95}}
                """, StandardCharsets.UTF_8);
        UiSettingsStore store = store();
        store.load();
        UiSettings s = store.settings();
        assertEquals("#4168FF", s.theme.accent);
        assertEquals(UiSettings.Density.COMFORTABLE, s.theme.density);
        assertEquals(30, s.glass.panelOpacity);
        assertEquals(100, s.glass.frost);
        assertEquals(90, s.glass.scrimOpacity);
    }

    @Test
    void malformedJsonIsBackedUpAndDefaultsUsed() throws Exception {
        Path file = dir.resolve("ui.json");
        Files.writeString(file, "{ this is not json", StandardCharsets.UTF_8);
        UiSettingsStore store = store();
        store.load();
        assertEquals("#4168FF", store.settings().theme.accent);
        assertNotNull(store.lastBackup());
        assertTrue(store.lastBackup().getFileName().toString().startsWith("ui.json.bak-"));
        assertEquals("{ this is not json", Files.readString(store.lastBackup()));
        assertFalse(Files.exists(file), "the corrupt file is moved aside");
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void savesAreDebouncedBy300Ms() throws Exception {
        UiSettingsStore store = store();
        store.load();
        store.settings().theme.accent = "#20C997";
        store.markDirty();
        clock.addAndGet(299);
        store.tick();
        assertFalse(Files.exists(dir.resolve("ui.json")));
        store.settings().glass.frost = 10;
        store.markDirty();
        clock.addAndGet(299);
        store.tick();
        assertFalse(Files.exists(dir.resolve("ui.json")), "each change restarts the 300 ms window");
        clock.addAndGet(1);
        store.tick();
        assertTrue(Files.exists(dir.resolve("ui.json")));
        JsonObject saved = JsonParser.parseString(Files.readString(dir.resolve("ui.json"))).getAsJsonObject();
        assertEquals("#20C997", saved.getAsJsonObject("theme").get("accent").getAsString());
        assertEquals(10, saved.getAsJsonObject("glass").get("frost").getAsInt());
        assertFalse(store.isDirty());
    }

    @Test
    void unknownKeysSurviveSaveAndRoundTrip() throws Exception {
        Path file = dir.resolve("ui.json");
        Files.writeString(file, "{\"schemaVersion\":99,\"futureFeature\":{\"x\":1},\"theme\":{\"accent\":\"#FF4FA3\",\"newThemeKey\":true}}");
        UiSettingsStore store = store();
        store.load();
        assertEquals("#FF4FA3", store.settings().theme.accent);
        store.settings().hud.overlay.enabled = false;
        store.markDirty();
        store.flush();
        JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertTrue(saved.has("futureFeature"));
        assertTrue(saved.getAsJsonObject("theme").get("newThemeKey").getAsBoolean());
        assertEquals(99, saved.get("schemaVersion").getAsInt(), "a newer schema version is never downgraded");
        assertFalse(saved.getAsJsonObject("hud").getAsJsonObject("overlay").get("enabled").getAsBoolean());

        UiSettingsStore reloaded = store();
        reloaded.load();
        assertFalse(reloaded.settings().hud.overlay.enabled);
    }

    @Test
    void pre013FileGetsUpdateDefaults() throws Exception {
        Files.writeString(dir.resolve("ui.json"), """
                {"schemaVersion":3}
                """, StandardCharsets.UTF_8);
        UiSettingsStore store = store();
        store.load();
        UiSettings s = store.settings();
        assertNotNull(s.updates);
        assertNull(s.updates.dismissedBannerVersion);
    }

    @Test
    void dismissedVersionRoundTrip() throws Exception {
        Files.writeString(dir.resolve("ui.json"), """
                {"schemaVersion":3,"updates":null,"futureKey":{"x":1}}
                """, StandardCharsets.UTF_8);
        UiSettingsStore store = store();
        store.load();
        assertNotNull(store.settings().updates);

        store.settings().updates.dismissedBannerVersion = "0.1.4";
        store.markDirty();
        store.flush();

        JsonObject saved = JsonParser.parseString(Files.readString(dir.resolve("ui.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("0.1.4", saved.getAsJsonObject("updates").get("dismissedBannerVersion").getAsString());
        assertEquals(1, saved.getAsJsonObject("futureKey").get("x").getAsInt());

        UiSettingsStore reloaded = store();
        reloaded.load();
        assertEquals("0.1.4", reloaded.settings().updates.dismissedBannerVersion);
    }

    @Test
    void blankDismissedVersionIsTreatedAsUnset() throws Exception {
        Files.writeString(dir.resolve("ui.json"), "{\"updates\":{\"dismissedBannerVersion\":\"  \"}}", StandardCharsets.UTF_8);
        UiSettingsStore store = store();
        store.load();
        assertNull(store.settings().updates.dismissedBannerVersion);
    }

    @Test
    void existingMusicSettingsGainControlsWithoutLosingAnchorOrUnknownKeys() throws Exception {
        Path file = dir.resolve("ui.json");
        Files.writeString(file, """
                {"schemaVersion":7,"hud":{"music":{"enabled":true,"showCover":true,"centered":false,
                 "offsetX":91,"offsetY":14,"future":123}}}
                """);
        UiSettingsStore original = store();
        original.load();
        var music = original.settings().hud.music;
        assertTrue(music.enabled && music.showCover && music.showControls);
        assertEquals(UiSettings.ControlsMode.ALWAYS, music.controlsMode);
        assertFalse(music.centered);
        assertEquals(91, music.offsetX);
        music.showControls = false;
        music.controlsMode = UiSettings.ControlsMode.CURSOR_FREE;
        original.markDirty();
        original.flush();
        UiSettingsStore copy = store();
        copy.load();
        assertFalse(copy.settings().hud.music.showControls);
        assertEquals(UiSettings.ControlsMode.CURSOR_FREE, copy.settings().hud.music.controlsMode);
        assertEquals(14, copy.settings().hud.music.offsetY);
        assertEquals(123, JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                .getAsJsonObject("hud").getAsJsonObject("music").get("future").getAsInt());
        copy.settings().hud.music.controlsMode = null;
        assertEquals(UiSettings.ControlsMode.ALWAYS, copy.settings().normalize().hud.music.controlsMode);
    }
}

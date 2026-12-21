package furrynix.grenadehelper.ui.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The menu reads its strings from the two language files directly (the live RU / EN switch), so a key missing from
 * either one would show up as a raw key on screen. Every {@code fc.*} literal in the client sources must resolve in
 * both languages, and no string may be left that nothing reads.
 */
class MenuLocalizationTest {
    private static final Pattern KEY = Pattern.compile("\"(fc\\.[a-zA-Z0-9_.]+)\"");

    private static JsonObject lang(String code) throws IOException {
        try (InputStream stream = MenuLocalizationTest.class.getResourceAsStream("/assets/furrynixclient/lang/" + code + ".json")) {
            assertNotNull(stream, code);
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everyKeyTheClientUsesExistsInBothLanguagesAndNoneIsLeftOver() throws IOException {
        Path sources = Path.of("src", "client", "java");
        assertTrue(Files.isDirectory(sources), "tests run from the project directory");
        Set<String> keys = new TreeSet<>();
        List<String> prefixes = new ArrayList<>();
        try (Stream<Path> files = Files.walk(sources)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher matcher = KEY.matcher(Files.readString(file));
                while (matcher.find()) {
                    String key = matcher.group(1);
                    if (key.endsWith(".")) {
                        prefixes.add(key);
                    } else {
                        keys.add(key);
                    }
                }
            }
        }
        assertTrue(keys.contains("fc.ui.app.name") && keys.contains("fc.ui.hud.editor"), "the scan found the UI strings");
        for (String code : new String[] {"ru_ru", "en_us"}) {
            JsonObject lang = lang(code);
            for (String key : keys) {
                assertTrue(lang.has(key), code + " is missing " + key);
                assertFalse(lang.get(key).getAsString().isBlank(), code + " has an empty " + key);
            }
            for (String key : lang.keySet()) {
                if (key.startsWith("fc.")) {
                    assertTrue(keys.contains(key) || prefixes.stream().anyMatch(key::startsWith), code + " keeps an unused string: " + key);
                }
            }
        }
    }

    @Test
    void menuAndWatermarkUseTheClientBrand() throws IOException {
        for (String language : List.of("en_us", "ru_ru")) {
            JsonObject strings = lang(language);
            assertEquals("Furrynix Client", strings.get("fc.ui.app.name").getAsString());
            assertEquals("Furrynix Client", strings.get("key.category.furrynixclient.general").getAsString());
        }
        try (var stream = getClass().getResourceAsStream("/assets/furrynixclient/textures/gui/sprites/fc.png")) {
            assertNotNull(stream);
            var sprite = javax.imageio.ImageIO.read(stream);
            String[] rows = {"11111001111", "11000011000", "11110011000",
                    "11000011000", "11000011000", "11000001111"};
            for (int y = 0; y < rows.length; y++) {
                for (int x = 0; x < rows[y].length(); x++) {
                    assertEquals(rows[y].charAt(x) == '1' ? 255 : 0, sprite.getRGB(x * 4 + 2, y * 4 + 2) >>> 24);
                }
            }
        }
    }

    @Test
    void sidebarAndModuleTitlesAreTranslated() throws IOException {
        JsonObject ru = lang("ru_ru");
        JsonObject en = lang("en_us");
        for (UiSettings.Section section : UiSettings.Section.values()) {
            String key = "fc.ui.section." + section.name().toLowerCase(Locale.ROOT);
            assertTrue(ru.has(key) && en.has(key), key);
        }
        for (String id : new String[] {"sky", "lighting", "jump", "world_particles", "outline", "music", "overlay", "afk", "keys", "theme", "accent",
                "particles", "motion", "glass"}) {
            String key = "fc.ui.module." + id;
            assertTrue(ru.has(key) && en.has(key), key);
        }
        assertEquals("Lighting & Color", en.get("fc.ui.module.lighting").getAsString());
        assertEquals("Sky & Atmosphere", en.get("fc.ui.module.sky").getAsString());
        assertEquals("Saturation", en.get("fc.ui.visuals.saturation").getAsString());
        assertEquals("Насыщенность", ru.get("fc.ui.visuals.saturation").getAsString());
        for (var state : furrynix.grenadehelper.auth.AccessState.values()) {
            String key = "fc.ui.gate." + state.name().toLowerCase(Locale.ROOT);
            for (String suffix : new String[] {"_title", "_message"}) {
                assertTrue(ru.has(key + suffix) && en.has(key + suffix), key + suffix);
            }
        }
        for (UiSettings.LightingPreset preset : UiSettings.LightingPreset.values()) {
            String key = "fc.ui.visuals.preset." + preset.name().toLowerCase(Locale.ROOT);
            assertTrue(ru.has(key) && en.has(key), key);
        }
    }
}

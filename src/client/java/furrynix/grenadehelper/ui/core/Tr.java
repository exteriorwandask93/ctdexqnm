package furrynix.grenadehelper.ui.core;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import furrynix.grenadehelper.config.UiSettings;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.IllegalFormatException;
import java.util.Map;

/**
 * Translated UI strings ({@code fc.*}). The menu has its own language switch, so the texts come straight from the
 * mod's two language files instead of Minecraft's current language: flipping RU / EN in the command bar changes every
 * string on the next frame. A key missing in the chosen language falls back to the other one, then to the key.
 */
public final class Tr {
    private static final Map<UiSettings.Language, Map<String, String>> TABLES = new EnumMap<>(UiSettings.Language.class);

    private Tr() {
    }

    public static String t(String key, Object... args) {
        UiSettings.Language language = language();
        String template = table(language).get(key);
        if (template == null) {
            template = table(language == UiSettings.Language.RU ? UiSettings.Language.EN : UiSettings.Language.RU).get(key);
        }
        if (template == null) {
            return key;
        }
        if (args.length == 0) {
            return template;
        }
        try {
            return String.format(template, args);
        } catch (IllegalFormatException malformed) {
            return template;
        }
    }

    public static UiSettings.Language language() {
        UiSettings.Language language = UiRuntime.settings().theme.language;
        return language == null ? UiSettings.Language.RU : language;
    }

    /** True when {@code key} has a text in the given language file. */
    public static boolean has(UiSettings.Language language, String key) {
        return table(language).containsKey(key);
    }

    private static synchronized Map<String, String> table(UiSettings.Language language) {
        Map<String, String> table = TABLES.get(language);
        if (table == null) {
            table = load(language == UiSettings.Language.RU ? "ru_ru" : "en_us");
            TABLES.put(language, table);
        }
        return table;
    }

    private static Map<String, String> load(String code) {
        try (InputStream stream = Tr.class.getResourceAsStream("/assets/furrynixclient/lang/" + code + ".json")) {
            if (stream == null) {
                return Map.of();
            }
            Map<String, String> parsed = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8),
                    new TypeToken<Map<String, String>>() { }.getType());
            return parsed == null ? Map.of() : parsed;
        } catch (Exception unreadable) {
            return Map.of();
        }
    }
}

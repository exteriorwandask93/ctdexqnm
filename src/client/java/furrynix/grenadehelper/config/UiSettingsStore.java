package furrynix.grenadehelper.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Loads and saves {@link UiSettings} to {@code ui.json}.
 * Saves are debounced: {@link #markDirty()} schedules a write {@value #SAVE_DEBOUNCE_MS} ms after the last change,
 * performed by {@link #tick()} on the client thread.
 */
public final class UiSettingsStore {
    public static final long SAVE_DEBOUNCE_MS = 300L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path path;
    private final LongSupplier clock;
    private final List<Runnable> listeners = new ArrayList<>();
    private UiSettings settings;
    private JsonObject rawRoot = new JsonObject();
    private long dirtySince = -1L;
    private int revision;
    private Path lastBackup;

    public UiSettingsStore(Path path, LongSupplier clock) {
        this.path = path;
        this.clock = clock;
        this.settings = new UiSettings().normalize();
    }

    public static UiSettingsStore loadDefault() {
        Path base = ClientData.directory();
        UiSettingsStore store = new UiSettingsStore(base.resolve("ui.json"), System::currentTimeMillis);
        store.load();
        return store;
    }

    public UiSettings settings() {
        return settings;
    }

    /** Increments whenever settings change; consumers cache derived tokens per revision. */
    public int revision() {
        return revision;
    }

    public Path path() {
        return path;
    }

    public Path lastBackup() {
        return lastBackup;
    }

    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    public void load() {
        lastBackup = null;
        rawRoot = new JsonObject();
        if (!Files.exists(path)) {
            settings = new UiSettings().normalize();
            changed(false);
            return;
        }
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement element = JsonParser.parseString(json);
            if (!element.isJsonObject()) {
                throw new IllegalStateException("ui.json root is not an object");
            }
            rawRoot = element.getAsJsonObject();
            if (rawRoot.get("theme") instanceof JsonObject theme && !theme.has("lastSection")
                    && theme.get("lastTab") instanceof JsonPrimitive oldTab && oldTab.isString()) {
                String tab = oldTab.getAsString();
                theme.addProperty("lastSection", "APPEARANCE".equals(tab) ? "INTERFACE" : tab);
            }
            UiSettings parsed = GSON.fromJson(rawRoot, UiSettings.class);
            int loadedVersion = parsed == null ? UiSettings.SCHEMA_VERSION : parsed.schemaVersion;
            settings = (parsed == null ? new UiSettings() : parsed).normalize();
            if (loadedVersion < 6) {
                // Pre-0.1.7 looks keep their own accent; only the untouched default moves to the new one. Untouched
                // 0.1.4 presets first follow their 0.1.5 refresh. The file is rewritten on the next change.
                ThemePresets.adoptRedesign(settings, loadedVersion < 4);
            }
        } catch (Exception exception) {
            backupCorruptFile();
            rawRoot = new JsonObject();
            settings = new UiSettings().normalize();
        }
        changed(false);
    }

    /** Records a change; the file is written once no further change happens for 300 ms. */
    public void markDirty() {
        settings.normalize();
        dirtySince = clock.getAsLong();
        changed(true);
    }

    public boolean isDirty() {
        return dirtySince >= 0;
    }

    public void tick() {
        if (dirtySince >= 0 && clock.getAsLong() - dirtySince >= SAVE_DEBOUNCE_MS) {
            flush();
        }
    }

    public void flush() {
        if (dirtySince < 0) {
            return;
        }
        save();
    }

    public void resetToDefaults() {
        settings = new UiSettings().normalize();
        markDirty();
    }

    private void save() {
        try {
            Files.createDirectories(path.getParent());
            JsonObject serialized = GSON.toJsonTree(settings).getAsJsonObject();
            JsonObject merged = rawRoot.deepCopy();
            // Bind IDs are map entries, not forward-compatible fields. Missing entries were removed.
            if (merged.get("theme") instanceof JsonObject theme) {
                theme.remove("moduleBinds");
            }
            deepMerge(merged, serialized);
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(merged), StandardCharsets.UTF_8);
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            rawRoot = merged;
            dirtySince = -1L;
        } catch (IOException ignored) {
            dirtySince = clock.getAsLong();
        }
    }

    private void backupCorruptFile() {
        try {
            Path backup = path.resolveSibling(path.getFileName() + ".bak-" + clock.getAsLong());
            Files.move(path, backup, StandardCopyOption.REPLACE_EXISTING);
            lastBackup = backup;
        } catch (IOException ignored) {
        }
    }

    private void changed(boolean notify) {
        revision++;
        if (notify) {
            for (Runnable listener : listeners) {
                listener.run();
            }
        }
    }

    /** Copies known values over the original document so keys unknown to this version survive a save. */
    private static void deepMerge(JsonObject target, JsonObject source) {
        for (Map.Entry<String, JsonElement> entry : source.entrySet()) {
            JsonElement existing = target.get(entry.getKey());
            JsonElement value = entry.getValue();
            if (existing != null && existing.isJsonObject() && value.isJsonObject()) {
                deepMerge(existing.getAsJsonObject(), value.getAsJsonObject());
            } else {
                target.add(entry.getKey(), value);
            }
        }
    }
}

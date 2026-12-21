package furrynix.grenadehelper.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ClientDataTest {
    @Test
    void migratesOnlyClientFilesOnceAndIgnoresRemovedSettings(@TempDir Path config) throws IOException {
        Path old = Files.createDirectory(config.resolve("grenadehelper"));
        Files.createDirectory(old.resolve("profiles"));
        Files.writeString(old.resolve("ui.json"), """
                {"schemaVersion":7, "theme":{"lastSection":"LINEUPS","font":"RUBIK","favorites":["music"]},
                 "hud":{"overlay":{"offsetX":42},"aim":"obsolete","music":{"enabled":true}},
                 "visuals":{"sky":"BLACK_HOLE"},"grenadeColors":42,"maps":false,
                 "perf":{"lowLatency":true,"hideSigns":true},"inputLag":"obsolete"}
                """);
        Files.writeString(old.resolve("maps.json"), "{}");
        Files.writeString(old.resolve("profiles/night.json"), "night");
        Files.writeString(old.resolve("profiles.json"), "[]");
        Files.writeString(old.resolve("access.json"), "settings");
        Files.writeString(old.resolve("access-cache.json"), "cache");

        Path target = ClientData.migrate(config);
        assertEquals(config.resolve("furrynixclient"), target);
        assertFalse(Files.exists(target.resolve("maps.json")));
        assertEquals("night", Files.readString(target.resolve("profiles/night.json")));
        assertEquals("[]", Files.readString(target.resolve("profiles.json")));
        assertEquals("settings", Files.readString(target.resolve("access.json")));
        assertEquals("cache", Files.readString(target.resolve("access-cache.json")));
        var store = new UiSettingsStore(target.resolve("ui.json"), () -> 0L);
        store.load();
        assertNull(store.lastBackup());
        UiSettings settings = store.settings();
        assertEquals(UiSettings.Section.ALL, settings.theme.lastSection);
        assertEquals(UiSettings.FontFace.RUBIK, settings.theme.font);
        assertTrue(settings.theme.favorites.contains("music"));
        assertTrue(settings.hud.music.enabled);
        assertEquals(42, settings.hud.overlay.offsetX);
        assertEquals(UiSettings.SkyPreset.BLACK_HOLE, settings.visuals.sky);

        Files.writeString(target.resolve("ui.json"), "{}");
        Files.delete(target.resolve("access-cache.json"));
        assertEquals(target, ClientData.migrate(config));
        assertEquals("{}", Files.readString(target.resolve("ui.json")));
        assertFalse(Files.exists(target.resolve("access-cache.json")));
        assertTrue(Files.exists(old.resolve("access-cache.json")));
    }
}

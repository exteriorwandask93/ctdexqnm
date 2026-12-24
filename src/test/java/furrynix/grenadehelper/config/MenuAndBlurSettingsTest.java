package furrynix.grenadehelper.config;

import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MenuAndBlurSettingsTest {
    @TempDir Path dir;

    private UiSettingsStore load() {
        var store = new UiSettingsStore(dir.resolve("ui.json"), () -> 1L);
        store.load();
        assertNull(store.lastBackup());
        return store;
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"hud\":{}}",
            "{\"hud\":{\"music\":{\"enabled\":true}}}",
            "{\"hud\":{\"keystrokes\":{\"enabled\":true}}}",
            "{\"hud\":{\"tiktokWidth\":144},\"display\":{\"borderlessFullscreen\":true}}",
            "{\"hud\":{\"tiktokHeight\":240,\"tiktokHideWhenInactive\":true}}"
    })
    void oldProfilesKeepExistingPreferencesAndReceiveDefaults(String document) throws IOException {
        Files.writeString(dir.resolve("ui.json"), document.replaceFirst("\\{",
                "{\"schemaVersion\":7,\"theme\":{\"moduleBinds\":{\"sky\":77}},\"visuals\":{\"sky\":\"PEARL_HALO\"},"));
        var store = load();
        var settings = store.settings();
        assertTrue(settings.theme.customMainMenu);
        assertFalse(settings.visuals.motionBlurEnabled);
        assertEquals(45, settings.visuals.motionBlurStrength);
        assertEquals(77, settings.theme.moduleBinds.get("sky"));
        assertEquals(UiSettings.SkyPreset.PEARL_HALO, settings.visuals.sky);
        settings.theme.customMainMenu = false;
        settings.visuals.motionBlurEnabled = true;
        settings.visuals.motionBlurStrength = 87;
        UiRuntime.install(store);
        ClientModules.setBind("motion_blur", 71);
        var saved = load().settings();
        assertFalse(saved.theme.customMainMenu);
        assertTrue(saved.visuals.motionBlurEnabled);
        assertEquals(87, saved.visuals.motionBlurStrength);
        assertEquals(71, saved.theme.moduleBinds.get("motion_blur"));
        ClientModules.setBind("motion_blur", 0);
        assertFalse(load().settings().theme.moduleBinds.containsKey("motion_blur"));
    }

    @Test
    void freshProfileAndStrengthLimits() {
        var settings = load().settings();
        assertTrue(settings.theme.customMainMenu);
        assertFalse(settings.visuals.motionBlurEnabled);
        assertEquals(45, settings.visuals.motionBlurStrength);
        settings.visuals.motionBlurStrength = -1;
        assertEquals(5, settings.normalize().visuals.motionBlurStrength);
        settings.visuals.motionBlurStrength = 101;
        assertEquals(100, settings.normalize().visuals.motionBlurStrength);
    }
}

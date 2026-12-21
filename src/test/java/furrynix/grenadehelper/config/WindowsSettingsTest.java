package furrynix.grenadehelper.config;

import furrynix.grenadehelper.display.DisplayMode;
import furrynix.grenadehelper.hud.TikTokOverlay;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class WindowsSettingsTest {
    @TempDir Path dir;

    private UiSettingsStore load() {
        var store = new UiSettingsStore(dir.resolve("ui.json"), () -> 1L);
        store.load();
        assertNull(store.lastBackup());
        return store;
    }

    private static void assertOptIn(UiSettings settings) {
        assertFalse(settings.display.borderlessFullscreen);
        assertFalse(settings.display.autoSwitchDisplayMode);
        assertFalse(settings.hud.tiktokEnabled);
        assertFalse(settings.hud.tiktokStretchCompensate);
        assertEquals(DisplayMode.DESKTOP, DisplayMode.saved(settings.display));
    }

    @Test
    void freshAndVersionOneConfigsStayOptIn() throws IOException {
        assertOptIn(load().settings());
        Files.writeString(dir.resolve("ui.json"), """
                {"schemaVersion":7,"hud":{"music":{"enabled":true}},"theme":{"moduleBinds":{"sky":71}}}
                """);
        var old = load().settings();
        assertOptIn(old);
        assertTrue(old.hud.music.enabled);
        assertEquals(71, old.theme.moduleBinds.get("sky"));
        Files.writeString(dir.resolve("ui.json"), """
                {"schemaVersion":7,"hud":{"keystrokes":{"enabled":true,"showWasd":false}},
                 "visuals":{"sky":"IMAGE","skyImage":"sky.png"}}
                """);
        var current = load().settings();
        assertOptIn(current);
        assertTrue(current.hud.keystrokes.enabled);
        assertFalse(current.hud.keystrokes.showWasd);
        assertEquals("sky.png", current.visuals.skyImage);
    }

    @Test
    void preferencesPersistIndependentlyOfFullscreen() {
        var store = load();
        var settings = store.settings();
        var mode = new DisplayMode(1280, 960, 80);
        mode.save(settings.display);
        settings.display.autoSwitchDisplayMode = true;
        settings.hud.tiktokEnabled = true;
        settings.hud.tiktokStretchCompensate = true;
        settings.hud.tiktokWidth = 150;
        settings.hud.tiktokOpacity = 75;
        settings.hud.tiktokPosition.offsetX = 39;
        store.markDirty();
        store.flush();
        var copy = load().settings();
        assertEquals(mode, DisplayMode.saved(copy.display));
        assertTrue(copy.display.autoSwitchDisplayMode);
        assertFalse(copy.display.borderlessFullscreen);
        assertTrue(copy.hud.tiktokEnabled && copy.hud.tiktokStretchCompensate);
        assertEquals(150, copy.hud.tiktokWidth);
        assertEquals(75, copy.hud.tiktokOpacity);
        assertEquals(39, copy.hud.tiktokPosition.offsetX);
    }

    @Test
    void interactiveKeyCanBeClearedAcrossRestarts() {
        UiRuntime.install(load());
        ClientModules.setBind(TikTokOverlay.BIND, 75);
        UiRuntime.install(load());
        assertEquals(75, ClientModules.bind(TikTokOverlay.BIND));
        ClientModules.setBind(TikTokOverlay.BIND, 0);
        assertFalse(load().settings().theme.moduleBinds.containsKey(TikTokOverlay.BIND));
    }
}

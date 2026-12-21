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
        assertFalse(settings.hud.tiktokHideWhenInactive);
        assertEquals(192, settings.hud.tiktokHeight);
        assertEquals("", settings.hud.tiktokProxy);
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
    void olderOverlaySettingsAndProxyEditsRoundTrip() throws IOException {
        Files.writeString(dir.resolve("ui.json"), """
                {"schemaVersion":7,"hud":{"tiktokEnabled":true,"tiktokWidth":150}}
                """);
        var store = load();
        assertEquals("", store.settings().hud.tiktokProxy);
        assertTrue(store.settings().hud.tiktokEnabled);
        store.settings().hud.tiktokProxy = "SOCKS5://LOCALHOST:1080";
        store.markDirty();
        store.flush();
        store = load();
        assertEquals("socks5://localhost:1080", store.settings().hud.tiktokProxy);
        assertEquals(150, store.settings().hud.tiktokWidth);
        store.settings().hud.tiktokProxy = "";
        store.markDirty();
        store.flush();
        assertEquals("", load().settings().hud.tiktokProxy);
    }

    @Test
    void malformedSavedProxyDoesNotLaunchDirectly() throws IOException {
        Files.writeString(dir.resolve("ui.json"), """
                {"hud":{"tiktokEnabled":true,"tiktokProxy":"host:80 --extra","music":{"enabled":true}}}
                """);
        var hud = load().settings().hud;
        assertFalse(hud.tiktokEnabled);
        assertEquals("", hud.tiktokProxy);
        assertTrue(hud.music.enabled);
    }

    @Test
    void migratesWidthOnlyOverlayWithoutLosingProxyOrAccountSettings() throws IOException {
        Files.writeString(dir.resolve("ui.json"), """
                {"schemaVersion":7,"hud":{"tiktokEnabled":true,"tiktokWidth":144,"tiktokProxy":"localhost:1080",
                    "tiktokPosition":{"offsetX":37},"tiktokStretchCompensate":true}}
                """);
        var store = load();
        var hud = store.settings().hud;
        assertEquals(256, hud.tiktokHeight);
        assertEquals(144, hud.tiktokWidth);
        assertEquals(37, hud.tiktokPosition.offsetX);
        assertEquals("localhost:1080", hud.tiktokProxy);
        assertTrue(hud.tiktokEnabled && hud.tiktokStretchCompensate);
        assertFalse(hud.tiktokHideWhenInactive);
        hud.tiktokHideWhenInactive = true;
        hud.tiktokHeight = 300;
        hud.tiktokWidth = 320;
        store.markDirty();
        store.flush();
        var saved = load().settings().hud;
        assertEquals(300, saved.tiktokHeight);
        assertEquals(320, saved.tiktokWidth);
        assertTrue(saved.tiktokHideWhenInactive);
        assertEquals("localhost:1080", saved.tiktokProxy);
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

package furrynix.grenadehelper.display;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import java.util.List;

import static furrynix.grenadehelper.display.DisplayMode.DESKTOP;
import static org.junit.jupiter.api.Assertions.*;

class DisplayModeTest {
    private static final DisplayMode STRETCHED = new DisplayMode(1280, 960, 80);
    private static final DisplayMode FULL_HD = new DisplayMode(1920, 1080, 60);

    @Test
    void desktopFirstThenUniqueModesByWidthHeightAndRefreshDescending() {
        var slow = new DisplayMode(1280, 960, 60);
        var wide = new DisplayMode(1280, 720, 144);
        assertEquals(List.of(DESKTOP, FULL_HD, STRETCHED, slow, wide), DisplayMode.choices(
                List.of(wide, slow, STRETCHED, FULL_HD, STRETCHED, DESKTOP, new DisplayMode(0, 1, 60))));
        assertEquals("1280x960 @ 80 Hz", STRETCHED.label("Default"));
        assertEquals("Default", DESKTOP.label("Default"));
    }

    @Test
    void switchingRequiresBothTogglesAndSharedForeground() {
        var settings = new UiSettings.Display();
        var modes = List.of(DESKTOP, FULL_HD, STRETCHED);
        STRETCHED.save(settings);
        settings.borderlessFullscreen = true;
        assertEquals(DESKTOP, DisplayMode.target(settings, true, modes));
        settings.autoSwitchDisplayMode = true;
        assertEquals(STRETCHED, DisplayMode.target(settings, true, modes));
        assertEquals(DESKTOP, DisplayMode.target(settings, false, modes));
        FULL_HD.save(settings);
        assertEquals(FULL_HD, DisplayMode.target(settings, true, modes));
        settings.borderlessFullscreen = false;
        assertEquals(DESKTOP, DisplayMode.target(settings, true, modes));
        assertEquals(FULL_HD, DisplayMode.saved(settings));
    }

    @Test
    void fallbackDoesNotOverwriteThePreferredMode() {
        var display = new UiSettings.Display();
        assertEquals(DESKTOP, DisplayMode.saved(display));
        STRETCHED.save(display);
        assertEquals(DESKTOP, DisplayMode.saved(display).resolve(List.of(new DisplayMode(1280, 960, 75))));
        assertEquals(STRETCHED, DisplayMode.saved(display).resolve(List.of(FULL_HD, STRETCHED)));
        assertEquals(List.of(DESKTOP), DisplayMode.choices(List.of()));
        DESKTOP.save(display);
        assertEquals(DESKTOP, DisplayMode.saved(display));
    }
}

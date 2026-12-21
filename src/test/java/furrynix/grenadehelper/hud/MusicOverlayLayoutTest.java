package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class MusicOverlayLayoutTest {
    @Test
    void olderHudDefaultsOffAndCentersOnResize() {
        UiSettings settings = new UiSettings();
        settings.hud.music = null;
        UiSettings.Music music = settings.normalize().hud.music;
        assertFalse(music.enabled);
        for (int width : new int[]{480, 960}) {
            var at = MusicOverlayLayout.resolve(music, width, 270, null, 0);
            assertEquals((width - at.width()) / 2, at.x());
            assertEquals(6, at.y());
        }
    }

    @Test
    void defaultAvoidsInfoBarOnSmallScreensWithoutChangingSavedOffsets() {
        var music = new UiSettings.Music();
        var info = new InfoOverlayLayout.Position(6, 6);
        var at = MusicOverlayLayout.resolve(music, 320, 240, info, 158);
        assertTrue(at.x() > info.x() + 158);
        assertTrue(at.x() + at.width() <= 320);
        assertTrue(music.centered);
        assertEquals(0, music.offsetX);
        var narrow = MusicOverlayLayout.resolve(music, 220, 240, info, 158);
        assertTrue(narrow.y() >= info.y() + InfoOverlay.HEIGHT);
    }

    @Test
    void dragAnchorsIndependentlyAndResetKeepsDisplayPreferences() {
        UiSettings.Hud hud = new UiSettings.Hud();
        UiSettings.Music music = hud.music;
        music.compact = true;
        MusicOverlayLayout.place(music, 999, 999, 480, 270);
        assertFalse(music.centered);
        assertTrue(music.anchorRight && music.anchorBottom);
        var at = MusicOverlayLayout.resolve(music, 800, 400, null, 0);
        assertEquals(800 - at.width(), at.x());
        assertEquals(400 - MusicOverlayLayout.HEIGHT, at.y());
        assertFalse(hud.overlay.anchorRight);
        assertFalse(hud.overlay.anchorBottom);
        MusicOverlayLayout.place(music, -15, -9, 480, 270);
        assertEquals(0, music.offsetX);
        assertEquals(0, music.offsetY);
        MusicOverlayLayout.reset(music);
        assertTrue(music.centered);
        assertTrue(music.compact);
        assertEquals(6, music.offsetY);
        assertTrue(MusicOverlayLayout.resolve(music, 480, 270, null, 0).width()
                < MusicOverlayLayout.resolve(new UiSettings.Music(), 480, 270, null, 0).width());
    }

    @Test
    void hudHitsMatchRenderedGuiPixelsAtEveryScaleAndAnchor() {
        var music = new UiSettings.Music();
        for (int scale : new int[] {2, 3, 4}) {
            int width = 1920 / scale, height = 1080 / scale;
            for (boolean compact : new boolean[] {true, false}) {
                music.compact = compact;
                MusicOverlayLayout.place(music, width - 190, height - 40, width, height);
                var bounds = MusicOverlayLayout.resolve(music, width, height, null, 0);
                var buttons = MusicOverlayLayout.controls(bounds, music, false);
                assertNotNull(buttons);
                assertTrue(buttons.x() > bounds.x() + 40);
                assertTrue(buttons.x() + 3 * buttons.size() <= bounds.x() + bounds.width());
                assertTrue(buttons.y() + buttons.size() <= bounds.y() + MusicOverlayLayout.HEIGHT);
                for (int i = 0; i < 3; i++) {
                    int px = (buttons.x() + buttons.size() * i) * scale;
                    int py = buttons.y() * scale;
                    assertEquals(i, buttons.hit(px / (double) scale, py / (double) scale));
                    assertEquals(i, buttons.hit((px + buttons.size() * scale - 1) / (double) scale,
                            (py + buttons.size() * scale - 1) / (double) scale));
                }
                assertEquals(-1, buttons.hit(buttons.x() - 0.25, buttons.y()));
                assertEquals(-1, buttons.hit(buttons.x() + buttons.size() * 3, buttons.y()));
                assertEquals(-1, buttons.hit(buttons.x(), buttons.y() + buttons.size()));
            }
        }
    }

    @Test
    void cursorOnlyAndHiddenModesReserveNoButtonSpaceWhenInactive() {
        var music = new UiSettings.Music();
        var bounds = MusicOverlayLayout.resolve(music, 320, 240, null, 0);
        music.controlsMode = UiSettings.ControlsMode.CURSOR_FREE;
        assertNull(MusicOverlayLayout.controls(bounds, music, false));
        assertNotNull(MusicOverlayLayout.controls(bounds, music, true));
        music.showControls = false;
        assertNull(MusicOverlayLayout.controls(bounds, music, true));
    }
}

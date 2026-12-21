package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class InfoOverlayLayoutTest {
    private static final int W = 150;
    private static final int H = 16;

    @Test
    void defaultSitsInTheTopLeftCornerWithASmallMargin() {
        UiSettings settings = new UiSettings().normalize();
        assertTrue(settings.hud.overlay.enabled);
        assertEquals(new InfoOverlayLayout.Position(6, 6), InfoOverlayLayout.resolve(settings.hud.overlay, 480, 270, W, H));
    }

    @Test
    void olderFilesWithoutTheOverlaySectionGetDefaults() {
        UiSettings settings = new UiSettings();
        settings.hud.overlay = null;
        settings.normalize();
        assertNotNull(settings.hud.overlay);
        assertTrue(settings.hud.overlay.enabled);
        assertFalse(settings.hud.overlay.anchorRight);
        assertEquals(UiSettings.InfoOverlay.DEFAULT_MARGIN, settings.hud.overlay.offsetX);
    }

    @Test
    void draggedPositionIsClampedInsideTheScreen() {
        UiSettings.InfoOverlay overlay = new UiSettings.InfoOverlay();
        assertEquals(new InfoOverlayLayout.Position(0, 0), InfoOverlayLayout.place(overlay, -40, -9, 480, 270, W, H));
        assertEquals(new InfoOverlayLayout.Position(480 - W, 270 - H), InfoOverlayLayout.place(overlay, 9000, 9000, 480, 270, W, H));
        assertEquals(new InfoOverlayLayout.Position(480 - W, 270 - H), InfoOverlayLayout.resolve(overlay, 480, 270, W, H));
    }

    @Test
    void barKeepsItsCornerWhenTheWindowIsResized() {
        UiSettings.InfoOverlay overlay = new UiSettings.InfoOverlay();
        InfoOverlayLayout.place(overlay, 480 - W - 10, 270 - H - 4, 480, 270, W, H);
        assertTrue(overlay.anchorRight);
        assertTrue(overlay.anchorBottom);
        assertEquals(new InfoOverlayLayout.Position(960 - W - 10, 540 - H - 4), InfoOverlayLayout.resolve(overlay, 960, 540, W, H));

        InfoOverlayLayout.place(overlay, 12, 30, 960, 540, W, H);
        assertFalse(overlay.anchorRight);
        assertFalse(overlay.anchorBottom);
        assertEquals(new InfoOverlayLayout.Position(12, 30), InfoOverlayLayout.resolve(overlay, 320, 240, W, H));
    }

    @Test
    void savedOffsetsLargerThanASmallerWindowStayVisible() {
        UiSettings.InfoOverlay overlay = new UiSettings.InfoOverlay();
        InfoOverlayLayout.place(overlay, 400, 200, 1920, 1080, W, H);
        InfoOverlayLayout.Position small = InfoOverlayLayout.resolve(overlay, 320, 180, W, H);
        assertEquals(320 - W, small.x());
        assertEquals(180 - H, small.y());
        // A window narrower than the bar pins it to the left edge instead of going negative.
        assertEquals(0, InfoOverlayLayout.resolve(overlay, 100, 10, W, H).x());
        assertEquals(0, InfoOverlayLayout.resolve(overlay, 100, 10, W, H).y());
    }

    @Test
    void resetReturnsToTheDefaultCorner() {
        UiSettings.InfoOverlay overlay = new UiSettings.InfoOverlay();
        InfoOverlayLayout.place(overlay, 300, 200, 480, 270, W, H);
        overlay.resetPosition();
        assertEquals(new InfoOverlayLayout.Position(6, 6), InfoOverlayLayout.resolve(overlay, 480, 270, W, H));
    }

    @Test
    void pingFallsBackToDashesWithoutARemoteLatency() {
        assertEquals("14", InfoOverlayLayout.pingValue(true, 14));
        assertEquals("--", InfoOverlayLayout.pingValue(false, 14));
        assertEquals("--", InfoOverlayLayout.pingValue(true, 0));
        assertEquals("--", InfoOverlayLayout.pingValue(true, -1));
        assertEquals("9999", InfoOverlayLayout.pingValue(true, 123456));
    }
}

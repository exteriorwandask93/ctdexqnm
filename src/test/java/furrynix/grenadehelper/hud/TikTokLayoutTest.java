package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TikTokLayoutTest {
    @Test
    void stretchCorrectionNarrowsOnlyTheVideoWidth() {
        var hud = new UiSettings.Hud();
        var normal = TikTokLayout.resolve(hud, 640, 360);
        assertEquals(108, normal.width());
        assertEquals(192, normal.height());
        hud.tiktokStretchCompensate = true;
        var narrow = TikTokLayout.resolve(hud, 640, 360);
        assertEquals(81, narrow.width());
        assertEquals(normal.height(), narrow.height());
    }

    @Test
    void scaledOverlayStaysInsideWindowAndRetainsAnchor() {
        var hud = new UiSettings.Hud();
        hud.tiktokWidth = 240;
        hud.tiktokPosition.anchorRight = hud.tiktokPosition.anchorBottom = true;
        hud.tiktokPosition.offsetX = hud.tiktokPosition.offsetY = 0;
        for (int scale : new int[]{2, 3, 4}) {
            int w = 1280 / scale, h = 960 / scale;
            var bounds = TikTokLayout.resolve(hud, w, h);
            assertEquals(w, bounds.x() + bounds.width());
            assertEquals(h, bounds.y() + bounds.height());
            assertTrue(bounds.x() >= 0 && bounds.y() >= 0);
            assertEquals(bounds.height() * 9.0 / 16, bounds.width(), 1);
        }
        hud.tiktokPosition.offsetX = hud.tiktokPosition.offsetY = 16384;
        var small = TikTokLayout.resolve(hud, 90, 320);
        assertEquals(new TikTokLayout.Bounds(0, 0, 90, 160), small);
    }

    @Test
    void helperReceivesAbsolutePixelsAlphaAndInteractionOnly() {
        var bounds = new TikTokLayout.Bounds(10, 20, 81, 192);
        assertEquals("SHOW -1890 60 243 576 230 0", bounds.command(-1920, 0, 3, 90, false));
        assertEquals("SHOW 20 -1040 162 384 255 1", bounds.command(0, -1080, 2, 100, true));
    }
}

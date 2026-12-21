package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KeystrokesTest {
    @Test
    void optionalRowsRespectVisibility() {
        var keys = new UiSettings.Keystrokes();
        assertEquals(94, Keystrokes.bounds(keys, 640, 360).height());
        keys.showCps = false;
        assertEquals(88, Keystrokes.bounds(keys, 640, 360).height());
        keys.showMouse = false;
        keys.showSpace = false;
        var base = Keystrokes.bounds(keys, 640, 360);
        assertEquals(50, base.height());
        assertEquals(76, base.width());
    }

    @Test
    void dragAndResizeAtEveryGuiScaleStayOnScreen() {
        var keys = new UiSettings.Keystrokes();
        keys.scale = 180;
        for (int scale : new int[]{2, 3, 4}) {
            int width = 1280 / scale, height = 720 / scale;
            var at = Keystrokes.bounds(keys, width, height);
            InfoOverlayLayout.place(keys, width, height, width, height, at.width(), at.height());
            at = Keystrokes.bounds(keys, width, height);
            assertEquals(width, at.x() + at.width());
            assertEquals(height, at.y() + at.height());
            assertTrue(at.x() >= 0 && at.y() >= 0);
            assertEquals(6, Keystrokes.snap(8, width));
            assertEquals(width / 2, Keystrokes.snap(width / 2 - 2, width));
        }
        var tiny = Keystrokes.bounds(keys, 80, 75);
        assertTrue(tiny.width() <= 80 && tiny.height() <= 75);
    }

    @Test
    void countsSeparatePressesBetweenFramesForOneSecond() {
        var clicks = new Keystrokes.Clicks();
        clicks.press(0);
        clicks.press(5);
        clicks.press(300);
        assertEquals(3, clicks.count(999));
        assertEquals(2, clicks.count(1000));
        assertEquals(1, clicks.count(1005));
        assertEquals(0, clicks.count(1300));
    }
}

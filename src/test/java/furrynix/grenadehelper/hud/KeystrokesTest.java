package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class KeystrokesTest {
    @ParameterizedTest
    @CsvSource({
            "true,  false, false, 50, -1, -1",
            "false, true,  false, 18,  0, -1",
            "false, false, true,  16, -1,  0",
            "true,  true,  false, 70, 52, -1",
            "true,  false, true,  68, -1, 52",
            "false, true,  true,  36,  0, 20",
            "true,  true,  true,  88, 52, 72",
            "false, false, false,  0, -1, -1"
    })
    void visibleRowsPackFromTheTop(boolean wasd, boolean mouse, boolean space, int height, int mouseY, int spaceY) {
        var keys = new UiSettings.Keystrokes();
        keys.showWasd = wasd;
        keys.showMouse = mouse;
        keys.showSpace = space;
        var bounds = Keystrokes.bounds(keys, 640, 360);
        assertEquals(height > 0, keys.hasElements());
        assertEquals(height == 0 ? 0 : 76, bounds.width());
        assertEquals(height, bounds.height());
        assertEquals(mouseY, bounds.mouseY());
        assertEquals(spaceY, bounds.spaceY());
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
}

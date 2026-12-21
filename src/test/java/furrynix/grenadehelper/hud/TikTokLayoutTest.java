package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.hud.TikTokLayout.Bounds;
import furrynix.grenadehelper.hud.TikTokLayout.Viewport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static furrynix.grenadehelper.hud.TikTokLayout.*;
import static org.junit.jupiter.api.Assertions.*;

class TikTokLayoutTest {
    private final Viewport view = new Viewport(640, 480, 2, false);
    private final Bounds start = new Bounds(150, 100, 150, 240);

    @Test
    void stretchCorrectionNarrowsOnlyTheVideoWidth() {
        var hud = new UiSettings().normalize().hud;
        var normal = new Viewport(640, 360, 3, false).resolve(hud);
        assertEquals(108, normal.width());
        assertEquals(192, normal.height());
        var stretched = new Viewport(640, 360, 3, true);
        var narrow = stretched.resolve(hud);
        assertEquals(81, narrow.width());
        assertEquals(normal.height(), narrow.height());
        stretched.save(hud, start);
        assertEquals(200, hud.tiktokWidth);
        assertEquals(start, stretched.resolve(hud));
    }

    @ParameterizedTest
    @CsvSource({
        "150,100,170,130,130,210", "299,100,150,130,170,210",
        "150,339,170,100,130,270", "299,339,150,100,170,270",
        "150,220,170,100,130,240", "299,220,150,100,170,240",
        "225,100,150,130,150,210", "225,339,150,100,150,270"
    })
    void eachGripResizesOnlyItsOwnEdges(int x, int y, int left, int top, int width, int height) {
        int grip = start.grip(x, y);
        assertNotEquals(0, grip);
        assertEquals(new Bounds(left, top, width, height), view.resize(start, grip, 20, 30, false));
        assertEquals(0, start.grip(225, 220));
    }

    @Test
    void cornerLockKeepsTheOppositeCornerAndNineBySixteen() {
        for (int grip : new int[]{LEFT | TOP, LEFT | BOTTOM, RIGHT | TOP, RIGHT | BOTTOM}) {
            var result = view.resize(start, grip, 10, -20, true);
            assertEquals(result.height() * 9.0 / 16, result.width(), 0.51);
            assertEquals((grip & LEFT) != 0 ? start.right() : start.x(),
                    (grip & LEFT) != 0 ? result.right() : result.x());
            assertEquals((grip & TOP) != 0 ? start.bottom() : start.y(),
                    (grip & TOP) != 0 ? result.bottom() : result.y());
        }
        assertEquals(240, view.resize(start, RIGHT, 50, 0, true).height());
    }

    @Test
    void resizeClampsToPixelMinimumAndActualViewport() {
        var hud = new UiSettings().normalize().hud;
        for (int scale : new int[]{2, 3, 4}) {
            var viewport = new Viewport(1280 / scale, 960 / scale, scale, true);
            var initial = viewport.resolve(hud);
            var small = viewport.resize(initial, RIGHT | BOTTOM, -500, -500, false);
            assertEquals(Math.ceilDiv(180, scale), small.width());
            assertEquals(Math.ceilDiv(260, scale), small.height());
            var full = viewport.resize(initial, RIGHT | BOTTOM, 5000, 5000, false);
            assertEquals(viewport.width(), full.right());
            assertEquals(viewport.height(), full.bottom());
            viewport.save(hud, full);
            assertEquals(full, viewport.resolve(hud));
            var topLeft = viewport.resize(full, LEFT | TOP, -500, -500, false);
            assertEquals(0, topLeft.x());
            assertEquals(0, topLeft.y());
        }
    }

    @Test
    void commandsCarryAbsolutePixelsOpacityInteractionVirtualKeyAndChatMode() {
        var bounds = new Bounds(10, 20, 108, 192);
        assertEquals("SHOW -1890 60 324 576 230 0 0 0", bounds.pixels(-1920, 0, 3).command(90, false, 0, false));
        assertEquals("SHOW 20 -1040 216 384 255 1 75 1", bounds.pixels(0, -1080, 2).command(100, true, 75, true));
    }
}

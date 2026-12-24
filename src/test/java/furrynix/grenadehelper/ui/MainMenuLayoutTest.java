package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.ui.MainMenuLayout.Box;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MainMenuLayoutTest {
    @ParameterizedTest
    @CsvSource({"1280,960", "1920,1080", "320,240"})
    void actionsStayInTheirOwnPanelsAtEachGuiScale(int pixelsWide, int pixelsHigh) {
        for (int scale = 1; scale <= (pixelsWide == 320 ? 1 : 4); scale++) {
            int width = Math.ceilDiv(pixelsWide, scale);
            int height = Math.ceilDiv(pixelsHigh, scale);
            var layout = MainMenuLayout.fit(width, height);
            var window = new Box(0, 0, width, height);
            var nav = layout.navigation();
            inside(window, nav);
            inside(window, layout.updates());
            assertTrue(nav.right() < layout.updates().x());
            inside(layout.updates(), MainMenuLayout.updateAction(layout.updates()));
            var buttons = List.of(layout.row(0), layout.row(1), layout.row(2), layout.row(3),
                    layout.quit(), layout.utility(0), layout.utility(1));
            for (var a : buttons) {
                inside(nav, a);
                assertTrue(a.y() > nav.y() + 46);
                for (var b : buttons) {
                    if (a == b) continue;
                    assertTrue(a.right() < b.x() || b.right() < a.x() || a.bottom() < b.y() || b.bottom() < a.y());
                }
            }
        }
    }

    private static void inside(Box outer, Box inner) {
        assertTrue(inner.width() > 0 && inner.height() > 0);
        assertTrue(inner.x() >= outer.x() && inner.y() >= outer.y());
        assertTrue(inner.right() <= outer.right() && inner.bottom() <= outer.bottom());
    }
}

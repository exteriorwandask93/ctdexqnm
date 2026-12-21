package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;

/** The default stays centered on resize; manual placement switches to nearest-edge offsets. */
public final class MusicOverlayLayout {
    public static final int HEIGHT = 20;
    private static final int GAP = 6;
    public static final int BUTTON = 14;
    public static final int CONTROLS_WIDTH = 3 * BUTTON;

    public record Controls(int x, int y, int size) {
        public int hit(double mx, double my) {
            if (mx < x || mx >= x + 3 * size || my < y || my >= y + size) {
                return -1;
            }
            return (int) ((mx - x) / size);
        }
    }

    static Controls controls(Bounds pill, UiSettings.Music music, boolean cursorFree) {
        if (!music.showControls || (music.controlsMode == UiSettings.ControlsMode.CURSOR_FREE && !cursorFree)
                || pill.width < 88) {
            return null;
        }
        return new Controls(pill.x + pill.width - CONTROLS_WIDTH - 5, pill.y + 2, BUTTON);
    }

    public record Bounds(int x, int y, int width) {}

    private MusicOverlayLayout() {
    }

    public static Bounds resolve(UiSettings.Music music, int screenW, int screenH,
                                 InfoOverlayLayout.Position info, int infoWidth) {
        int width = width(music, screenW);
        int x = music.anchorRight ? screenW - width - music.offsetX : music.offsetX;
        int y = music.anchorBottom ? screenH - HEIGHT - music.offsetY : music.offsetY;
        if (music.centered) {
            x = (screenW - width) / 2;
            if (info != null && y < info.y() + InfoOverlay.HEIGHT + GAP && y + HEIGHT + GAP > info.y()
                    && x < info.x() + infoWidth + GAP && x + width + GAP > info.x()) {
                int right = info.x() + infoWidth + GAP;
                int leftSpace = info.x() - 2 * GAP;
                int rightSpace = screenW - right - GAP;
                if (Math.max(leftSpace, rightSpace) >= 88) {
                    width = Math.min(width, Math.max(leftSpace, rightSpace));
                    x = rightSpace >= leftSpace ? right : info.x() - GAP - width;
                } else {
                    y = info.y() + InfoOverlay.HEIGHT + GAP;
                }
            }
        }
        return new Bounds(clamp(x, screenW - width), clamp(y, screenH - HEIGHT), width);
    }

    public static void place(UiSettings.Music music, int x, int y, int screenW, int screenH) {
        music.centered = false;
        int width = width(music, screenW);
        int px = clamp(x, screenW - width);
        int py = clamp(y, screenH - HEIGHT);
        music.anchorRight = px + width / 2 > screenW / 2;
        music.anchorBottom = py + HEIGHT / 2 > screenH / 2;
        music.offsetX = music.anchorRight ? screenW - width - px : px;
        music.offsetY = music.anchorBottom ? screenH - HEIGHT - py : py;
    }

    public static void reset(UiSettings.Music music) {
        music.centered = true;
        music.anchorRight = false;
        music.anchorBottom = false;
        music.offsetX = 0;
        music.offsetY = GAP;
    }

    private static int width(UiSettings.Music music, int screenW) {
        return Math.min(screenW, music.compact ? 126 : 172);
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }
}

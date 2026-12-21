package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;

/**
 * Screen placement of the info overlay. The saved offsets are measured from the nearest horizontal and vertical screen
 * edge, so the bar keeps its corner across window resizes, and the resolved position is always clamped on-screen.
 */
public final class InfoOverlayLayout {
    public record Position(int x, int y) {
    }

    private InfoOverlayLayout() {
    }

    /** Top-left corner of a {@code w × h} bar for the saved placement, clamped inside the screen. */
    public static Position resolve(UiSettings.InfoOverlay overlay, int screenW, int screenH, int w, int h) {
        int offsetX = overlay.offsetX == null ? UiSettings.InfoOverlay.DEFAULT_MARGIN : overlay.offsetX;
        int offsetY = overlay.offsetY == null ? UiSettings.InfoOverlay.DEFAULT_MARGIN : overlay.offsetY;
        int x = Boolean.TRUE.equals(overlay.anchorRight) ? screenW - w - offsetX : offsetX;
        int y = Boolean.TRUE.equals(overlay.anchorBottom) ? screenH - h - offsetY : offsetY;
        return new Position(clamp(x, screenW - w), clamp(y, screenH - h));
    }

    /** Saves a dragged top-left corner, clamping it on-screen and anchoring it to the nearest edges. */
    public static Position place(UiSettings.InfoOverlay overlay, int x, int y, int screenW, int screenH, int w, int h) {
        int px = clamp(x, screenW - w);
        int py = clamp(y, screenH - h);
        boolean right = px + w / 2 > screenW / 2;
        boolean bottom = py + h / 2 > screenH / 2;
        overlay.anchorRight = right;
        overlay.anchorBottom = bottom;
        overlay.offsetX = right ? screenW - w - px : px;
        overlay.offsetY = bottom ? screenH - h - py : py;
        return new Position(px, py);
    }

    /** Ping text: the latency in milliseconds, or dashes in singleplayer and before the server reports one. */
    public static String pingValue(boolean remoteServer, int latencyMs) {
        return remoteServer && latencyMs > 0 ? String.valueOf(Math.min(latencyMs, 9999)) : "--";
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(Math.max(0, max), value));
    }
}

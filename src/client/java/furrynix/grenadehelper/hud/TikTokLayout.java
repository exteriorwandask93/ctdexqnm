package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;
import net.minecraft.client.util.Window;

public final class TikTokLayout {
    public static final int MIN_WIDTH = 180;
    public static final int MIN_HEIGHT = 260;
    public static final int LEFT = 1, RIGHT = 2, TOP = 4, BOTTOM = 8;
    private static final int GRIP = 5;

    private TikTokLayout() {}

    public record Bounds(int x, int y, int width, int height) {
        public int right() { return x + width; }
        public int bottom() { return y + height; }

        public boolean contains(double mx, double my) {
            return mx >= x && mx < right() && my >= y && my < bottom();
        }

        public int grip(double mx, double my) {
            if (!contains(mx, my)) return 0;
            int horizontal = mx < x + GRIP ? LEFT : mx >= right() - GRIP ? RIGHT : 0;
            int vertical = my < y + GRIP ? TOP : my >= bottom() - GRIP ? BOTTOM : 0;
            return horizontal | vertical;
        }

        public Bounds pixels(int windowX, int windowY, int scale) {
            return new Bounds(windowX + x * scale, windowY + y * scale, width * scale, height * scale);
        }

        public String geometry() {
            return x + " " + y + " " + width + " " + height;
        }

        public String command(int opacity, boolean interactive, int vk, boolean hideOnExit) {
            int alpha = Math.round(Math.clamp(opacity, 0, 100) * 2.55F);
            return "SHOW " + geometry() + " " + alpha + " " + (interactive ? 1 : 0)
                    + " " + vk + " " + (hideOnExit ? 1 : 0);
        }
    }

    public record Viewport(int width, int height, int scale, boolean compensate) {
        public static Viewport of(Window window, UiSettings.Hud hud) {
            int scale = Math.max(1, window.getScaleFactor());
            return new Viewport(window.getWidth() / scale, window.getHeight() / scale, scale, hud.tiktokStretchCompensate);
        }

        private double factor() { return compensate ? 0.75 : 1; }
        private int minWidth() { return Math.min(width, Math.ceilDiv(MIN_WIDTH, scale)); }
        private int minHeight() { return Math.min(height, Math.ceilDiv(MIN_HEIGHT, scale)); }

        public Bounds resolve(UiSettings.Hud hud) {
            int w = Math.clamp(Math.round(hud.tiktokWidth * factor()), minWidth(), width);
            int h = Math.clamp(hud.tiktokHeight, minHeight(), height);
            var pos = InfoOverlayLayout.resolve(hud.tiktokPosition, width, height, w, h);
            return new Bounds(pos.x(), pos.y(), w, h);
        }

        public void save(UiSettings.Hud hud, Bounds box) {
            hud.tiktokWidth = (int) Math.round(box.width / factor());
            hud.tiktokHeight = box.height;
            InfoOverlayLayout.place(hud.tiktokPosition, box.x, box.y, width, height, box.width, box.height);
        }

        public Bounds resize(Bounds start, int grip, int dx, int dy, boolean lock) {
            boolean left = (grip & LEFT) != 0, top = (grip & TOP) != 0;
            boolean horizontal = (grip & (LEFT | RIGHT)) != 0;
            boolean vertical = (grip & (TOP | BOTTOM)) != 0;
            int maxW = left ? start.right() : width - start.x;
            int maxH = top ? start.bottom() : height - start.y;
            int w = horizontal ? Math.clamp(start.width + (left ? -dx : dx), minWidth(), maxW) : start.width;
            int h = vertical ? Math.clamp(start.height + (top ? -dy : dy), minHeight(), maxH) : start.height;
            if (lock && horizontal && vertical) {
                double aspect = 9.0 / 16 * factor();
                int min = Math.max(minHeight(), (int) Math.ceil(minWidth() / aspect));
                int max = Math.min(maxH, (int) Math.floor(maxW / aspect));
                // If a free-form box is too close to an edge, shift the anchor just enough to lock.
                int limit = Math.min(height, (int) Math.floor(width / aspect));
                if (limit >= min) {
                    h = Math.clamp(Math.abs(dx) > Math.abs(dy) * aspect ? Math.round(w / aspect) : h,
                            min, Math.max(min, max));
                    w = (int) Math.round(h * aspect);
                }
            }
            int x = Math.clamp(left ? start.right() - w : start.x, 0, width - w);
            int y = Math.clamp(top ? start.bottom() - h : start.y, 0, height - h);
            return new Bounds(x, y, w, h);
        }
    }
}

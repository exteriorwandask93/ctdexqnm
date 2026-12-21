package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.UiSettings;

public final class TikTokLayout {
    private TikTokLayout() {}

    public record Bounds(int x, int y, int width, int height) {
        public String command(int windowX, int windowY, int scale, int opacity, boolean interactive) {
            int alpha = Math.round(Math.clamp(opacity, 0, 100) * 2.55F);
            return "SHOW " + (windowX + x * scale) + " " + (windowY + y * scale) + " "
                    + width * scale + " " + height * scale + " " + alpha + " " + (interactive ? 1 : 0);
        }
    }

    public static Bounds resolve(UiSettings.Hud hud, int screenWidth, int screenHeight) {
        double aspect = 9.0 / 16 * (hud.tiktokStretchCompensate ? 0.75 : 1);
        int height = Math.min(screenHeight, (int) Math.round(hud.tiktokWidth * 16.0 / 9));
        height = Math.min(height, (int) Math.round(screenWidth / aspect));
        int width = Math.min(screenWidth, (int) Math.round(height * aspect));
        var pos = InfoOverlayLayout.resolve(hud.tiktokPosition, screenWidth, screenHeight, width, height);
        return new Bounds(pos.x(), pos.y(), width, height);
    }
}

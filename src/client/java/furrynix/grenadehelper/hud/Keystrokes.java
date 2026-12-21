package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.OverlayMoveScreen;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tween;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;

public final class Keystrokes {
    private static final int WIDTH = 76;
    private static final int[] KEYS = {GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_SPACE};
    private static final String[] LABELS = {"W", "A", "S", "D", "SPACE", "LMB", "RMB"};
    private static final Tween[] PRESS = new Tween[LABELS.length];
    private static final Clicks[] CLICKS = {new Clicks(), new Clicks()};

    static {
        for (int i = 0; i < PRESS.length; i++) PRESS[i] = new Tween(0);
    }

    private Keystrokes() {}

    static final class Clicks {
        private final ArrayDeque<Long> times = new ArrayDeque<>();

        void press(long now) {
            count(now);
            times.addLast(now);
        }

        int count(long now) {
            while (!times.isEmpty() && times.getFirst() <= now - 1000) times.removeFirst();
            return times.size();
        }
    }

    public static void click(int button) {
        if (button >= 0 && button < CLICKS.length && UiRuntime.settings().hud.keystrokes.enabled) {
            CLICKS[button].press(System.nanoTime() / 1_000_000);
        }
    }

    public record Bounds(int x, int y, int width, int height, float scale) {}

    public static Bounds bounds(UiSettings.Keystrokes k, int width, int height) {
        int rows = 50 + (k.showMouse ? k.showCps ? 26 : 20 : 0) + (k.showSpace ? 18 : 0);
        float scale = Math.min(k.scale / 100F, Math.min(width / (float) WIDTH, height / (float) rows));
        int w = Math.min(width, (int) Math.ceil(WIDTH * scale));
        int h = Math.min(height, (int) Math.ceil(rows * scale));
        var pos = InfoOverlayLayout.resolve(k, width, height, w, h);
        return new Bounds(pos.x(), pos.y(), w, h, scale);
    }

    public static int snap(int value, int available) {
        for (int guide : new int[]{6, available / 2, available - 6}) {
            if (Math.abs(value - guide) <= 3) return guide;
        }
        return value;
    }

    public static void renderHud(DrawContext ctx, SupabaseAccessController access) {
        MinecraftClient client = MinecraftClient.getInstance();
        var k = UiRuntime.settings().hud.keystrokes;
        if (!k.enabled || access.proof().isEmpty() || client.options.hudHidden || client.getDebugHud().shouldShowDebugHud()
                || client.currentScreen instanceof OverlayMoveScreen) return;
        draw(ctx, bounds(k, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight()), 1, false);
    }

    public static void draw(DrawContext ctx, Bounds b, float alpha, boolean selected) {
        var k = UiRuntime.settings().hud.keystrokes;
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(b.x(), b.y());
        m.scale(b.scale(), b.scale());
        alpha *= k.opacity / 100F;
        tile(ctx, 0, 26, 0, 24, 24, alpha, false);
        for (int i = 1; i <= 3; i++) tile(ctx, i, (i - 1) * 26, 26, 24, 24, alpha, false);
        int y = 52;
        if (k.showMouse) {
            int h = k.showCps ? 24 : 18;
            tile(ctx, 5, 0, y, 37, h, alpha, k.showCps);
            tile(ctx, 6, 39, y, 37, h, alpha, k.showCps);
            y += h + 2;
        }
        if (k.showSpace) tile(ctx, 4, 0, y, WIDTH, 16, alpha, false);
        m.popMatrix();
        if (selected) GlassRenderer.ring(ctx, b.x(), b.y(), b.width(), b.height(), 5, ThemeTokens.current().focus);
    }

    private static void tile(DrawContext ctx, int i, int x, int y, int w, int h, float alpha, boolean cps) {
        var client = MinecraftClient.getInstance();
        var window = client.getWindow();
        boolean down = client.currentScreen == null && client.isWindowFocused() && (i < KEYS.length
                ? InputUtil.isKeyPressed(window, KEYS[i]) : GLFW.glfwGetMouseButton(window.getHandle(), i - 5) == GLFW.GLFW_PRESS);
        float press = PRESS[i].toggle(down, 55, 210, Easing.OUT_CUBIC);
        var t = ThemeTokens.current();
        int radius = Math.min(7, t.cardRadius);
        if (press > 0) GlassRenderer.panel(ctx, x - 1, y - 1, w + 2, h + 2, radius + 1, Colors.mulAlpha(t.accentGlow, press * alpha));
        int fill = Colors.mix(t.solid ? t.shell : Colors.withAlpha(t.shell, 198), t.accent, press * 0.55F);
        GlassRenderer.panel(ctx, x, y, w, h, radius, Colors.mulAlpha(fill, alpha));
        GlassRenderer.ring(ctx, x, y, w, h, radius, Colors.mulAlpha(Colors.mix(t.strokeDefault, t.accent, press), alpha));
        Fonts.drawCenteredBoth(ctx, LABELS[i], i < 4 ? Fonts.Kind.BODY : Fonts.Kind.BADGE, x, y, w, cps ? 14 : h,
                Colors.mulAlpha(t.textPrimary, alpha));
        if (cps) {
            int count = CLICKS[i - 5].count(System.nanoTime() / 1_000_000);
            Fonts.drawCenteredBoth(ctx, count + " CPS", Fonts.Kind.BADGE, x, y + 11, w, 11, Colors.mulAlpha(t.textSecondary, alpha));
        }
    }
}

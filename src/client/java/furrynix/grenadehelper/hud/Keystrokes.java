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

public final class Keystrokes {
    private static final int GAP = 2;
    private static final int KEY = 24;
    private static final int WIDTH = 3 * KEY + 2 * GAP;
    private static final int MOUSE_WIDTH = (WIDTH - GAP) / 2;
    private static final int MOUSE_HEIGHT = 18;
    private static final int SPACE_HEIGHT = 16;
    private static final int[] KEYS = {GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_SPACE};
    private static final String[] LABELS = {"W", "A", "S", "D", "SPACE", "LMB", "RMB"};
    private static final Tween[] PRESS = new Tween[LABELS.length];

    static {
        for (int i = 0; i < PRESS.length; i++) PRESS[i] = new Tween(0);
    }

    private Keystrokes() {}

    public record Bounds(int x, int y, int width, int height, float scale, int mouseY, int spaceY) {}

    public static Bounds bounds(UiSettings.Keystrokes k, int width, int height) {
        if (!k.hasElements() || width <= 0 || height <= 0) return new Bounds(0, 0, 0, 0, 0, -1, -1);

        // Row offsets are local to the unscaled overlay; only visible rows contribute a gap.
        int next = k.showWasd ? 2 * (KEY + GAP) : 0;
        int mouseY = k.showMouse ? next : -1;
        if (k.showMouse) next += MOUSE_HEIGHT + GAP;
        int spaceY = k.showSpace ? next : -1;
        if (k.showSpace) next += SPACE_HEIGHT + GAP;
        int rows = next - GAP;
        float scale = Math.min(k.scale / 100F, Math.min(width / (float) WIDTH, height / (float) rows));
        int w = Math.min(width, (int) Math.ceil(WIDTH * scale));
        int h = Math.min(height, (int) Math.ceil(rows * scale));
        var pos = InfoOverlayLayout.resolve(k, width, height, w, h);
        return new Bounds(pos.x(), pos.y(), w, h, scale, mouseY, spaceY);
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
        if (b.width() == 0 || b.height() == 0) return;
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(b.x(), b.y());
        m.scale(b.scale(), b.scale());
        alpha *= k.opacity / 100F;
        if (k.showWasd) {
            tile(ctx, 0, KEY + GAP, 0, KEY, KEY, alpha);
            for (int i = 1; i <= 3; i++) tile(ctx, i, (i - 1) * (KEY + GAP), KEY + GAP, KEY, KEY, alpha);
        }
        if (b.mouseY() >= 0) {
            tile(ctx, 5, 0, b.mouseY(), MOUSE_WIDTH, MOUSE_HEIGHT, alpha);
            tile(ctx, 6, MOUSE_WIDTH + GAP, b.mouseY(), MOUSE_WIDTH, MOUSE_HEIGHT, alpha);
        }
        if (b.spaceY() >= 0) tile(ctx, 4, 0, b.spaceY(), WIDTH, SPACE_HEIGHT, alpha);
        m.popMatrix();
        if (selected) GlassRenderer.ring(ctx, b.x(), b.y(), b.width(), b.height(), 5, ThemeTokens.current().focus);
    }

    private static void tile(DrawContext ctx, int i, int x, int y, int w, int h, float alpha) {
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
        Fonts.drawCenteredBoth(ctx, LABELS[i], i < 4 ? Fonts.Kind.BODY : Fonts.Kind.BADGE, x, y, w, h,
                Colors.mulAlpha(t.textPrimary, alpha));
    }
}

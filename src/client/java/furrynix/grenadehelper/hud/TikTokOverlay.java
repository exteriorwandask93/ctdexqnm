package furrynix.grenadehelper.hud;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.WinDef.HWND;
import furrynix.grenadehelper.display.WindowsDisplay;
import furrynix.grenadehelper.ui.ClientConfigScreen;
import furrynix.grenadehelper.ui.OverlayMoveScreen;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.windows.User32;

import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.*;

public final class TikTokOverlay {
    public static final String BIND = "tiktok.interactive";
    private static volatile TikTokBridge bridge;
    private static boolean interactive;
    private static boolean hadFocus;
    private static boolean held;
    private static boolean closing;
    private static boolean resetting;
    private static String resetStatus;

    private TikTokOverlay() {}

    private static boolean exclusive(Window window) {
        return window.isFullscreen() && !WindowsDisplay.enabled();
    }

    public static String status() {
        if (!WindowsDisplay.supported()) return Tr.t("fc.ui.tiktok.windows");
        if (resetting) return Tr.t("fc.ui.tiktok.resetting");
        if (resetStatus != null) return Tr.t("fc.ui.tiktok." + resetStatus);
        if (exclusive(MinecraftClient.getInstance().getWindow())) return Tr.t("fc.ui.tiktok.exclusive");
        if (bridge == null || closing) return Tr.t("fc.ui.tiktok.note");
        if (bridge.error() != null) return Tr.t("fc.ui.tiktok." + bridge.error());
        if (bridge.window() == 0) return Tr.t("fc.ui.tiktok.starting");
        return Tr.t("fc.ui.tiktok.note");
    }

    public static boolean focused() {
        TikTokBridge current = bridge;
        if (current == null || current.window() == 0) return false;
        HWND foreground = com.sun.jna.platform.win32.User32.INSTANCE.GetForegroundWindow();
        return foreground != null && Pointer.nativeValue(foreground.getPointer()) == current.window();
    }

    public static boolean canFocus() {
        return WindowsDisplay.supported() && !resetting && !closing && UiRuntime.settings().hud.tiktokEnabled
                && !exclusive(MinecraftClient.getInstance().getWindow()) && bridge != null && bridge.error() == null;
    }

    public static void focus() {
        if (canFocus()) interactive = true;
    }

    public static boolean canReset() {
        return WindowsDisplay.supported() && !resetting;
    }

    public static void reset() {
        if (!canReset()) return;
        resetting = true;
        UiRuntime.settings().hud.tiktokEnabled = false;
        UiRuntime.store().markDirty();
        UiRuntime.store().flush();
        TikTokBridge current = bridge;
        stop();
        CompletableFuture.supplyAsync(() -> TikTokBridge.resetProfile(current)).whenComplete((ok, error) ->
                MinecraftClient.getInstance().execute(() -> {
                    resetStatus = Boolean.TRUE.equals(ok) ? "reset_done" : "reset_failed";
                    resetting = false;
                }));
    }

    private static void stop() {
        if (bridge != null) {
            bridge.close();
            closing = true;
        }
        interactive = hadFocus = held = false;
    }

    public static void shutdown() {
        TikTokBridge current = bridge;
        if (current != null) current.awaitClose();
    }

    public static void tick(MinecraftClient client, boolean ready) {
        if (!WindowsDisplay.supported()) return;
        var hud = UiRuntime.settings().hud;
        var window = client.getWindow();
        if (closing && bridge.stopped()) {
            bridge = null;
            closing = false;
        }
        if (!hud.tiktokEnabled || !ready || resetting) {
            stop();
            return;
        }
        if (closing) return;
        if (bridge != null && !bridge.usesProxy(hud.tiktokProxy)) {
            // Edge reads proxy flags only at startup. Wait for STOP before reusing the same profile.
            stop();
            return;
        }
        resetStatus = null;
        if (exclusive(window) || window.isMinimized() || client.currentScreen instanceof OverlayMoveScreen) {
            hide();
            return;
        }
        boolean overlayFocus = focused();
        if (!client.isWindowFocused() && !overlayFocus) {
            if (bridge != null && bridge.window() == 0) return;
            hide();
            return;
        }
        if (bridge == null) {
            bridge = new TikTokBridge(GLFWNativeWin32.glfwGetWin32Window(window.getHandle()), hud.tiktokProxy);
        }
        if (bridge.error() != null) return;
        if (hadFocus && !overlayFocus) interactive = false;
        hadFocus = overlayFocus;
        int key = ClientModules.bind(BIND);
        boolean down = key > 0 && (overlayFocus ? overlayKeyDown(key) : InputUtil.isKeyPressed(window, key));
        if (down && !held && (overlayFocus || client.currentScreen == null)) interactive = !interactive;
        held = down;
        if (client.currentScreen instanceof ClientConfigScreen && !interactive && !overlayFocus) {
            hide();
            return;
        }
        long handle = bridge.window();
        if (interactive && !overlayFocus && bridge.interactive() && handle != 0) {
            if (!com.sun.jna.platform.win32.User32.INSTANCE.SetForegroundWindow(new HWND(new Pointer(handle)))) {
                interactive = false;
            }
        }
        int scale = Math.max(1, window.getScaleFactor());
        var bounds = TikTokLayout.resolve(hud, window.getWidth() / scale, window.getHeight() / scale);
        bridge.send(bounds.command(window.getX(), window.getY(), scale, hud.tiktokOpacity, interactive));
    }

    // GLFW stops delivering key events while the dedicated Edge window has focus.
    private static boolean overlayKeyDown(int key) {
        int scan = glfwGetKeyScancode(key);
        if (scan < 0) return false;
        if ((scan & 0x100) != 0) scan = 0xE000 | (scan & 0xFF);
        int vk = com.sun.jna.platform.win32.User32.INSTANCE.MapVirtualKeyEx(scan, 3, null);
        return vk != 0 && User32.GetAsyncKeyState(vk) < 0;
    }

    private static void hide() {
        if (bridge != null) bridge.send("HIDE");
        interactive = hadFocus = false;
    }

    public static void preview(GhRender r, TikTokLayout.Bounds b, boolean selected) {
        var t = r.theme();
        int radius = Math.min(10, t.cardRadius);
        GlassRenderer.panel(r.ctx(), b.x(), b.y(), b.width(), b.height(), radius, r.c(Colors.withAlpha(t.shell, 210)));
        GlassRenderer.ring(r.ctx(), b.x(), b.y(), b.width(), b.height(), radius, r.c(selected ? t.focus : t.strokeDefault));
        Fonts.drawCenteredBoth(r.ctx(), Tr.t("fc.ui.module.tiktok"), Fonts.Kind.BODY, b.x(), b.y(),
                b.width(), b.height(), r.c(t.textPrimary));
    }
}

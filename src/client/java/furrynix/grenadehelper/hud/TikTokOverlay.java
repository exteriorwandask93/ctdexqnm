package furrynix.grenadehelper.hud;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.WinDef.HWND;
import furrynix.grenadehelper.display.WindowsDisplay;
import furrynix.grenadehelper.ui.ClientConfigScreen;
import furrynix.grenadehelper.ui.TikTokInteractScreen;
import furrynix.grenadehelper.ui.OverlayMoveScreen;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFWNativeWin32;

import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.*;

public final class TikTokOverlay {
    public static final String BIND = "tiktok.interactive";
    private static volatile TikTokBridge bridge;
    private static boolean interactive;
    private static boolean hadFocus;
    private static boolean held;
    private static boolean pendingGrab;
    private static boolean requestingFocus;
    private static int toggleVk;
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

    static boolean sharedFocus(boolean enabled, boolean interacting, boolean overlayForeground) {
        return enabled && interacting && overlayForeground;
    }

    public static boolean focused() {
        if (!interactive || bridge == null || bridge.window() == 0) return false;
        HWND foreground = com.sun.jna.platform.win32.User32.INSTANCE.GetForegroundWindow();
        return sharedFocus(UiRuntime.settings().hud.tiktokEnabled, interactive,
                foreground != null && Pointer.nativeValue(foreground.getPointer()) == bridge.window());
    }

    public static boolean canFocus() {
        return WindowsDisplay.supported() && !resetting && !closing && UiRuntime.settings().hud.tiktokEnabled
                && !exclusive(MinecraftClient.getInstance().getWindow()) && bridge != null && bridge.error() == null;
    }

    public static void focus() {
        if (!canFocus() || interactive) return;
        var client = MinecraftClient.getInstance();
        requestingFocus = true;
        toggleVk = toggleKey();
        interactive = true;
        client.setScreen(new TikTokInteractScreen(client.currentScreen));
        send(client.getWindow());
    }

    public static void leave(MinecraftClient client) {
        interactive = false;
        hadFocus = false;
        held = true;
        if (bridge != null && !closing) {
            if (UiRuntime.settings().hud.tiktokHideWhenInactive || !gameFocused(client.getWindow())) hide();
            else send(client.getWindow());
        }
    }

    static void exitEvent(MinecraftClient client, TikTokBridge source) {
        if (source == bridge && client.currentScreen instanceof TikTokInteractScreen screen) {
            screen.close();
            pendingGrab = client.currentScreen == null && !client.mouse.isCursorLocked();
        }
    }

    public static void lostFocus(MinecraftClient client) {
        if (bridge == null || focused()) return;
        // During a Win32 hand-off the foreground handle can briefly be null. Recheck on the next tick.
        if (interactive && com.sun.jna.platform.win32.User32.INSTANCE.GetForegroundWindow() == null) return;
        if (client.currentScreen instanceof TikTokInteractScreen screen) screen.close();
        hide();
    }

    public static void restart() {
        if (!canReset() || !UiRuntime.settings().hud.tiktokEnabled) return;
        stop();
    }

    public static boolean canReset() {
        return WindowsDisplay.supported() && !resetting;
    }

    public static void logout() {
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
        interactive = hadFocus = held = pendingGrab = false;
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
        if (!hud.tiktokEnabled || !ready || resetting || (bridge != null && !bridge.usesProxy(hud.tiktokProxy))) {
            if (client.currentScreen instanceof TikTokInteractScreen screen) screen.close();
            stop();
            return;
        }
        if (closing) return;
        resetStatus = null;
        boolean game = gameFocused(window);
        if (pendingGrab && game) {
            pendingGrab = false;
            if (client.currentScreen == null && !client.mouse.isCursorLocked()) client.mouse.lockCursor();
        }
        boolean edge = !game && focused();
        if (exclusive(window) || window.isMinimized() || (!game && !edge)
                || client.currentScreen instanceof OverlayMoveScreen) {
            if (client.currentScreen instanceof TikTokInteractScreen screen) screen.close();
            hide();
            return;
        }
        if (bridge == null) {
            bridge = new TikTokBridge(GLFWNativeWin32.glfwGetWin32Window(window.getHandle()), hud.tiktokProxy, pixels(window));
        }
        if (bridge.error() != null) {
            if (client.currentScreen instanceof TikTokInteractScreen screen) screen.close();
            return;
        }
        if (interactive && !(client.currentScreen instanceof TikTokInteractScreen)) leave(client);
        if (hadFocus && game && client.currentScreen instanceof TikTokInteractScreen screen) screen.close();
        hadFocus = edge;
        if (game && !interactive) {
            int key = ClientModules.bind(BIND);
            boolean down = key > 0 && InputUtil.isKeyPressed(window, key);
            if (down && !held && client.currentScreen == null && client.player != null) focus();
            held = down;
        }
        if (!interactive && (hud.tiktokHideWhenInactive || client.currentScreen instanceof ClientConfigScreen)) {
            hide();
            return;
        }
        long handle = bridge.window();
        if (interactive && requestingFocus && game && bridge.interactive() && handle != 0) {
            requestingFocus = false;
            com.sun.jna.platform.win32.User32.INSTANCE.SetForegroundWindow(new HWND(new Pointer(handle)));
        }
        send(window);
    }

    private static boolean gameFocused(Window window) {
        return glfwGetWindowAttrib(window.getHandle(), GLFW_FOCUSED) == GLFW_TRUE;
    }

    static int virtualKey(int key) {
        if (key >= GLFW_KEY_A && key <= GLFW_KEY_Z || key >= GLFW_KEY_0 && key <= GLFW_KEY_9) return key;
        if (key >= GLFW_KEY_F1 && key <= GLFW_KEY_F24) return 0x70 + key - GLFW_KEY_F1;
        if (key >= GLFW_KEY_KP_0 && key <= GLFW_KEY_KP_9) return 0x60 + key - GLFW_KEY_KP_0;
        return switch (key) {
            case GLFW_KEY_ESCAPE -> 0x1B;
            case GLFW_KEY_SPACE -> 0x20;
            case GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> 0x0D;
            case GLFW_KEY_TAB -> 0x09;
            case GLFW_KEY_LEFT_SHIFT -> 0xA0;
            case GLFW_KEY_RIGHT_SHIFT -> 0xA1;
            case GLFW_KEY_LEFT_CONTROL -> 0xA2;
            case GLFW_KEY_RIGHT_CONTROL -> 0xA3;
            case GLFW_KEY_LEFT_ALT -> 0xA4;
            case GLFW_KEY_RIGHT_ALT -> 0xA5;
            case GLFW_KEY_LEFT -> 0x25;
            case GLFW_KEY_UP -> 0x26;
            case GLFW_KEY_RIGHT -> 0x27;
            case GLFW_KEY_DOWN -> 0x28;
            default -> 0;
        };
    }

    private static int toggleKey() {
        int key = ClientModules.bind(BIND);
        if (key <= 0) return 0;
        int mapped = virtualKey(key);
        if (mapped != 0 && !(key >= GLFW_KEY_A && key <= GLFW_KEY_Z)) return mapped;
        int scan = glfwGetKeyScancode(key);
        if (scan <= 0) return mapped;
        if ((scan & 0x100) != 0) scan = 0xE000 | (scan & 0xFF);
        int vk = com.sun.jna.platform.win32.User32.INSTANCE.MapVirtualKeyEx(scan, 3, null);
        return vk > 0 && vk < 256 ? vk : mapped;
    }

    private static TikTokLayout.Bounds pixels(Window window) {
        var hud = UiRuntime.settings().hud;
        var view = TikTokLayout.Viewport.of(window, hud);
        return view.resolve(hud).pixels(window.getX(), window.getY(), view.scale());
    }

    private static void send(Window window) {
        var hud = UiRuntime.settings().hud;
        bridge.send(pixels(window).command(hud.tiktokOpacity, interactive, interactive ? toggleVk : 0, hud.tiktokHideWhenInactive));
    }

    private static void hide() {
        if (bridge != null) bridge.send("HIDE");
        interactive = hadFocus = false;
    }
}

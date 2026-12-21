package furrynix.grenadehelper.display;

import furrynix.grenadehelper.hud.TikTokOverlay;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.DEVMODE;
import org.lwjgl.system.windows.User32;

import java.util.ArrayList;
import java.util.List;

import static furrynix.grenadehelper.display.DisplayMode.DESKTOP;
import static org.lwjgl.glfw.GLFW.*;

public final class WindowsDisplay {
    private static long cachedMonitor;
    private static long refreshAt;
    private static List<DisplayMode> modes = List.of(DESKTOP);
    private static String adapter;
    private static DEVMODE original;
    private static DisplayMode applied = DESKTOP;
    private static DisplayMode rejected;
    private static long lastActive;
    private static long fittedMonitor;
    private static DisplayMode fittedTarget;
    private static long checkBoundsAt;
    private static boolean stopping;

    private WindowsDisplay() {}

    public static boolean supported() {
        return Platform.get() == Platform.WINDOWS;
    }

    public static boolean enabled() {
        return supported() && UiRuntime.settings().display.borderlessFullscreen;
    }

    public static List<DisplayMode> choices(Window window) {
        if (!supported()) return List.of(DESKTOP);
        var monitor = window.getMonitor();
        return monitor == null ? List.of(DESKTOP) : choices(monitor.getHandle());
    }

    private static List<DisplayMode> choices(long monitor) {
        long now = System.nanoTime();
        if (cachedMonitor != monitor || now >= refreshAt) {
            var found = new ArrayList<DisplayMode>();
            var list = glfwGetVideoModes(monitor);
            if (list != null) {
                for (var mode : list) found.add(new DisplayMode(mode.width(), mode.height(), mode.refreshRate()));
            }
            modes = DisplayMode.choices(found);
            cachedMonitor = monitor;
            refreshAt = now + 2_000_000_000L;
        }
        return modes;
    }

    public static boolean failed() {
        return rejected != null;
    }

    private static DEVMODE mode() {
        return DEVMODE.create().dmSize((short) DEVMODE.SIZEOF);
    }

    private static DisplayMode dimensions(DEVMODE mode) {
        return new DisplayMode(mode.dmPelsWidth(), mode.dmPelsHeight(), mode.dmDisplayFrequency());
    }

    private static boolean change(DEVMODE mode, int flags) {
        return User32.ChangeDisplaySettingsEx(adapter, mode, 0, flags, 0) == User32.DISP_CHANGE_SUCCESSFUL;
    }

    // Keep the first desktop snapshot across live changes, not the last requested game mode.
    private static void select(String device, DisplayMode target) {
        if (original == null) {
            DEVMODE desktop = mode();
            if (!User32.EnumDisplaySettingsEx(device, User32.ENUM_CURRENT_SETTINGS, desktop, 0)) {
                rejected = target;
                return;
            }
            original = desktop;
            adapter = device;
        }
        if (dimensions(original).equals(target)) {
            restore();
            return;
        }
        DEVMODE candidate = mode();
        for (int i = 0; User32.EnumDisplaySettingsEx(device, i, candidate, 0); i++) {
            if (candidate.dmBitsPerPel() == original.dmBitsPerPel() && dimensions(candidate).equals(target)
                    && change(candidate, User32.CDS_TEST) && change(candidate, User32.CDS_FULLSCREEN)) {
                applied = target;
                rejected = null;
                return;
            }
        }
        restore();
        rejected = target;
    }

    public static synchronized void restore() {
        fittedTarget = null;
        if (original != null && !applied.equals(DESKTOP) && !change(original, 0) && !change(null, 0)) {
            rejected = applied;
            return;
        }
        original = null;
        adapter = null;
        applied = DESKTOP;
        rejected = null;
    }

    public static synchronized void shutdown() {
        stopping = true;
        restore();
    }

    public static synchronized void fit(Window window, long monitor, boolean entering) {
        if (!supported() || stopping) return;
        var settings = UiRuntime.settings().display;
        boolean minimized = window.isMinimized();
        long handle = window.getHandle();
        long now = System.nanoTime();
        boolean focused = glfwGetWindowAttrib(handle, GLFW_FOCUSED) == GLFW_TRUE || TikTokOverlay.focused();
        if (focused) lastActive = now;
        // Allow the brief gap between the two foreground-window notifications.
        boolean active = !minimized && (focused || now - lastActive < 150_000_000L);
        DisplayMode target = DisplayMode.target(settings, active, settings.autoSwitchDisplayMode ? choices(monitor) : modes);
        if (entering || fittedMonitor != monitor || !target.equals(fittedTarget)) {
            if (fittedMonitor != monitor) restore();
            apply(monitor, target);
            fittedMonitor = monitor;
            fittedTarget = rejected != null && original != null ? null : target;
            checkBoundsAt = 0;
        }
        if (minimized || (!entering && now < checkBoundsAt)) return;
        checkBoundsAt = now + 500_000_000L;
        var mode = glfwGetVideoMode(monitor);
        if (mode == null) return;
        int[] x = new int[1], y = new int[1];
        glfwGetMonitorPos(monitor, x, y);
        if (entering || window.getX() != x[0] || window.getY() != y[0]) glfwSetWindowPos(handle, x[0], y[0]);
        if (entering || window.getWidth() != mode.width() || window.getHeight() != mode.height()) {
            glfwSetWindowSize(handle, mode.width(), mode.height());
        }
    }

    private static void apply(long monitor, DisplayMode target) {
        if (target.equals(DESKTOP)) {
            restore();
        } else {
            String device = GLFWNativeWin32.glfwGetWin32Adapter(monitor);
            if (adapter != null && !adapter.equals(device)) restore();
            if (device != null && (adapter == null || adapter.equals(device))
                    && !target.equals(applied) && !target.equals(rejected)) {
                select(device, target);
            }
        }
    }
}

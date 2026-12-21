package furrynix.grenadehelper.mixin;

import furrynix.grenadehelper.display.WindowsDisplay;
import net.minecraft.client.util.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static org.lwjgl.glfw.GLFW.*;

@Mixin(Window.class)
abstract class WindowMixin {
    @Shadow private boolean fullscreen;
    @Shadow private boolean currentFullscreen;
    @Shadow private int windowedX;
    @Shadow private int windowedY;
    @Shadow private int windowedWidth;
    @Shadow private int windowedHeight;
    @Shadow private int x;
    @Shadow private int y;
    @Shadow private int width;
    @Shadow private int height;
    @Shadow private void updateWindowRegion() { throw new AssertionError(); }

    @Unique private boolean fc$borderless;
    @Unique private int fc$decorated;
    @Unique private int fc$resizable;

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false), index = 3)
    private long fc$startupMonitor(long monitor) {
        return WindowsDisplay.enabled() ? 0 : monitor;
    }

    @Inject(method = "updateWindowRegion", at = @At("HEAD"), cancellable = true)
    private void fc$region(CallbackInfo ci) {
        if (!WindowsDisplay.supported()) return;
        Window window = (Window) (Object) this;
        long handle = window.getHandle();
        if (!fullscreen || !WindowsDisplay.enabled()) {
            if (fc$borderless) {
                fc$borderless = false;
                WindowsDisplay.restore();
                glfwSetWindowAttrib(handle, GLFW_RESIZABLE, fc$resizable);
                glfwSetWindowAttrib(handle, GLFW_DECORATED, fc$decorated);
                // Vanilla snapshots these when switching directly from borderless to exclusive.
                x = windowedX;
                y = windowedY;
                width = windowedWidth;
                height = windowedHeight;
            }
            return;
        }
        var monitor = window.getMonitor();
        if (monitor == null) {
            WindowsDisplay.restore();
            return;
        }
        if (!fc$borderless) {
            if (glfwGetWindowMonitor(handle) == 0) {
                windowedX = x;
                windowedY = y;
                windowedWidth = width;
                windowedHeight = height;
            } else {
                glfwSetWindowMonitor(handle, 0, windowedX, windowedY, windowedWidth, windowedHeight, GLFW_DONT_CARE);
            }
            fc$decorated = glfwGetWindowAttrib(handle, GLFW_DECORATED);
            fc$resizable = glfwGetWindowAttrib(handle, GLFW_RESIZABLE);
            glfwSetWindowAttrib(handle, GLFW_DECORATED, GLFW_FALSE);
            glfwSetWindowAttrib(handle, GLFW_RESIZABLE, GLFW_FALSE);
            fc$borderless = true;
        }
        WindowsDisplay.fit(window, monitor.getHandle(), true);
        // At startup the position and size callbacks have not been registered yet.
        int[] first = new int[1], second = new int[1];
        glfwGetWindowPos(handle, first, second);
        x = first[0];
        y = second[0];
        glfwGetWindowSize(handle, first, second);
        width = first[0];
        height = second[0];
        ci.cancel();
    }

    @Inject(method = "swapBuffers", at = @At("HEAD"))
    private void fc$syncRegion(CallbackInfo ci) {
        if (!fullscreen || !currentFullscreen || !WindowsDisplay.supported()) return;
        if (fc$borderless != WindowsDisplay.enabled()) {
            updateWindowRegion();
        } else if (fc$borderless) {
            Window window = (Window) (Object) this;
            var monitor = window.getMonitor();
            if (monitor == null) WindowsDisplay.restore();
            else WindowsDisplay.fit(window, monitor.getHandle(), false);
        }
    }
}

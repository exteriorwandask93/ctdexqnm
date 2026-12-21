package furrynix.grenadehelper.ui.core;

import org.lwjgl.glfw.GLFW;

/** Mouse event in GUI coordinates. */
public record GhMouse(double x, double y, int button, int modifiers, boolean doubled) {
    public boolean left() {
        return button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
    }

    public boolean shift() {
        return (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
    }
}

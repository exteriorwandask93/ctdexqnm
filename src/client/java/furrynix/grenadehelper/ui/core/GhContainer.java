package furrynix.grenadehelper.ui.core;

import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;

import java.util.ArrayList;
import java.util.List;

/** Holds children; renders in insertion order and dispatches pointer events topmost-first. */
public class GhContainer extends GhComponent {
    protected final List<GhComponent> children = new ArrayList<>();

    public <T extends GhComponent> T add(T child) {
        child.parent = this;
        children.add(child);
        return child;
    }

    public void remove(GhComponent child) {
        children.remove(child);
        child.parent = null;
    }

    public void clear() {
        for (GhComponent child : children) {
            child.parent = null;
        }
        children.clear();
    }

    public List<GhComponent> children() {
        return children;
    }

    @Override
    public void render(GhRender r) {
        renderChildren(r);
    }

    protected void renderChildren(GhRender r) {
        for (GhComponent child : children) {
            if (child.visible) {
                child.render(r);
            }
        }
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        for (int i = children.size() - 1; i >= 0; i--) {
            GhComponent child = children.get(i);
            if (child.visible && child.enabled && child.contains(mouse.x(), mouse.y()) && child.mouseClicked(mouse)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        for (int i = children.size() - 1; i >= 0; i--) {
            GhComponent child = children.get(i);
            if (child.visible && child.contains(mx, my) && child.mouseScrolled(mx, my, amount)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        return false;
    }

    @Override
    public boolean charTyped(CharInput input) {
        return false;
    }

    @Override
    public void collectFocusables(List<GhComponent> out) {
        if (!visible) {
            return;
        }
        super.collectFocusables(out);
        for (GhComponent child : children) {
            child.collectFocusables(out);
        }
    }

    @Override
    public boolean contains(double mx, double my) {
        return visible && mx >= x && mx < x + w && my >= y && my < y + h;
    }
}

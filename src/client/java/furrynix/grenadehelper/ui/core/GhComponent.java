package furrynix.grenadehelper.ui.core;

import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;

/** Base of the custom widget system: bounds, visibility, focus and input hooks. Rendering never mutates app state. */
public abstract class GhComponent {
    protected int x;
    protected int y;
    protected int w;
    protected int h;
    protected boolean visible = true;
    protected boolean enabled = true;
    protected GhComponent parent;
    protected GhScreen screen;
    protected String tooltip;
    protected final Tween hoverAnim = new Tween(0F);
    protected final Tween focusAnim = new Tween(0F);

    public GhComponent setBounds(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = Math.max(0, w);
        this.h = Math.max(0, h);
        layout();
        return this;
    }

    /** Positions children after a bounds change. */
    public void layout() {
    }

    public abstract void render(GhRender r);

    public boolean mouseClicked(GhMouse mouse) {
        return false;
    }

    public boolean mouseReleased(GhMouse mouse) {
        return false;
    }

    public boolean mouseDragged(GhMouse mouse, double dx, double dy) {
        return false;
    }

    public boolean mouseScrolled(double mx, double my, double amount) {
        return false;
    }

    public boolean keyPressed(KeyInput input) {
        return false;
    }

    public boolean charTyped(CharInput input) {
        return false;
    }

    public boolean isFocusable() {
        return false;
    }

    /** Text inputs return true so single-key shortcuts do not fire while typing. */
    public boolean consumesText() {
        return false;
    }

    public void onFocusChanged(boolean focused) {
    }

    public void collectFocusables(java.util.List<GhComponent> out) {
        if (visible && enabled && isFocusable()) {
            out.add(this);
        }
    }

    public boolean contains(double mx, double my) {
        return visible && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public boolean isFocused() {
        GhScreen owner = screen();
        return owner != null && owner.focused() == this;
    }

    public boolean isHovered(GhRender r) {
        return enabled && contains(r.mouseX(), r.mouseY());
    }

    public GhScreen screen() {
        if (screen != null) {
            return screen;
        }
        return parent == null ? null : parent.screen();
    }

    public void requestFocus() {
        GhScreen owner = screen();
        if (owner != null) {
            owner.focusComponent(this);
        }
    }

    /** Standard hover/focus bookkeeping; returns the hover tween value and registers tooltip and cursor. */
    protected float trackHover(GhRender r) {
        boolean hovered = isHovered(r);
        if (hovered && tooltip != null && !tooltip.isEmpty()) {
            r.screen().requestTooltip(this, tooltip);
        }
        focusAnim.toggle(isFocused() && r.screen().keyboardFocusVisible(), 100F, 100F, Easing.OUT_QUAD);
        return hoverAnim.toggle(hovered, 120F, 160F, Easing.OUT_QUAD);
    }

    public int x() { return x; }

    public GhComponent parent() {
        return parent;
    }
    public int y() { return y; }
    public int w() { return w; }
    public int h() { return h; }
    public boolean visible() { return visible; }
    public boolean enabled() { return enabled; }

    public GhComponent setVisible(boolean value) {
        visible = value;
        return this;
    }

    public GhComponent setEnabled(boolean value) {
        enabled = value;
        return this;
    }

    public GhComponent setTooltip(String value) {
        tooltip = value;
        return this;
    }

    public String tooltip() {
        return tooltip;
    }
}

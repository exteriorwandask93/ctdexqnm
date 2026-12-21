package furrynix.grenadehelper.ui.screen.tab;

import furrynix.grenadehelper.ui.MenuSessionState;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.GhContainer;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Smoothed;
import furrynix.grenadehelper.ui.core.Tween;

/**
 * Base for the menu views. Views lay out to the fixed content area; when a small window or high GUI scale makes the
 * content taller than the area, the tab itself scrolls (fallback only; at L/M sizes no tab overflows).
 */
public abstract class MenuTab extends GhContainer {
    private float scrollTarget;
    private final Smoothed scroll = new Smoothed(0F, 60F, 60F);
    private int contentHeight;
    private float laidOutScroll = -1F;
    private long lastScrollAt;
    private final Tween barAlpha = new Tween(0F);

    /** Positions children inside (x, y, w); returns the total content height. */
    protected abstract int layoutContent(int x, int y, int w, int h);

    /** Draws cards and static text behind children. */
    protected abstract void renderBackdrop(GhRender r);

    /** Inset of the content inside the view; the window already leaves a gutter around every view. */
    protected int pad() {
        return 0;
    }

    @Override
    public void layout() {
        int p = pad();
        float offset = scroll.value();
        contentHeight = layoutContent(x + p, Math.round(y + p - offset), w - p * 2, h - p * 2) + p * 2;
        laidOutScroll = offset;
        float max = Math.max(0, contentHeight - h);
        scrollTarget = Math.min(scrollTarget, max);
        if (offset > max) {
            scroll.snap(max);
            laidOutScroll = max;
            layoutContent(x + p, Math.round(y + p - max), w - p * 2, h - p * 2);
        }
    }

    protected boolean scrollable() {
        return contentHeight > h + 1;
    }

    public float scrollOffset() {
        return scroll.value();
    }

    public void restoreScroll(float offset) {
        scrollTarget = MenuSessionState.clamp(offset, contentHeight - h);
        scroll.snap(scrollTarget);
        layout();
    }

    public void resetScroll() {
        scrollTarget = 0F;
        scroll.snap(0F);
        layout();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        if (super.mouseScrolled(mx, my, amount)) {
            return true;
        }
        if (!scrollable()) {
            return false;
        }
        scrollTarget = (float) Math.max(0, Math.min(contentHeight - h, scrollTarget - amount * 36));
        lastScrollAt = AnimClock.now();
        return true;
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        if (!contains(mouse.x(), mouse.y())) {
            return false;
        }
        return super.mouseClicked(mouse);
    }

    @Override
    public void render(GhRender r) {
        scroll.update(scrollTarget, r.dtMs());
        if (Math.abs(scroll.value() - laidOutScroll) > 0.25F) {
            layout();
        }
        boolean clip = scrollable();
        if (clip) {
            r.ctx().enableScissor(x, y, x + w, y + h);
        }
        renderBackdrop(r);
        renderChildren(r);
        renderOverlay(r);
        if (clip) {
            r.ctx().disableScissor();
            float a = barAlpha.toggle(AnimClock.now() - lastScrollAt < 800L || r.over(x + w - 4, y, 10, h), 120F, 300F, Easing.OUT_QUAD);
            int trackH = h - 8;
            int thumbH = Math.max(18, Math.round(trackH * (h / (float) contentHeight)));
            int thumbY = y + 4 + Math.round((trackH - thumbH) * (scroll.value() / Math.max(1F, contentHeight - h)));
            GlassRenderer.panel(r.ctx(), x + w + 1, thumbY, 3, thumbH, 2, r.c(Colors.mulAlpha(Colors.pct(r.theme().accent, 80), 0.3F + 0.7F * a)));
        }
    }

    /** Drawn above children (e.g. drawers' scrims); default none. */
    protected void renderOverlay(GhRender r) {
    }
}

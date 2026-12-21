package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;

/** Key-cap hint chip (e.g. [H], Ctrl+F): ghost fill, 1 px ring, Badge type. */
public final class GhKeyHint {
    public static final int HEIGHT = 11;

    private GhKeyHint() {
    }

    public static int width(String key) {
        return Math.max(11, Fonts.width(key, Fonts.Kind.BADGE) + 6);
    }

    public static int draw(GhRender r, String key, int x, int y) {
        int w = width(key);
        GlassRenderer.panel(r.ctx(), x, y, w, HEIGHT, 3, r.c(r.theme().ghost));
        GlassRenderer.ring(r.ctx(), x, y, w, HEIGHT, 3, r.c(r.theme().strokeDefault));
        Fonts.drawCenteredBoth(r.ctx(), key, Fonts.Kind.BADGE, x, y, w, HEIGHT, r.c(r.theme().textTertiary));
        return w;
    }
}

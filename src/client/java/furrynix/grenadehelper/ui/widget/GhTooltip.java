package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhScreen;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import net.minecraft.client.gui.DrawContext;

import java.util.List;

/** Tooltip (§3.4): glass L3, padding 6, max width 220, offset (+10, +12), clamped to the window. */
public final class GhTooltip {
    public static final int MAX_WIDTH = 220;

    private GhTooltip() {
    }

    public static void draw(DrawContext context, ThemeTokens theme, String text, int x, int y, int screenW, int screenH, float alpha) {
        List<String> lines = GhScreen.wrap(text, Fonts.Kind.CAPTION, MAX_WIDTH - 12);
        int textW = 0;
        for (String line : lines) {
            textW = Math.max(textW, Fonts.width(line, Fonts.Kind.CAPTION));
        }
        int w = textW + 12;
        int h = lines.size() * Fonts.Kind.CAPTION.lineHeight + 10;
        int tx = Math.max(2, Math.min(x, screenW - w - 2));
        int ty = y + h > screenH - 2 ? Math.max(2, y - h - 16) : y;
        Surfaces.popover(context, theme, tx, ty, w, h, 6, alpha);
        int lineY = ty + 5;
        for (String line : lines) {
            Fonts.drawCentered(context, line, Fonts.Kind.CAPTION, tx + 6, lineY, Fonts.Kind.CAPTION.lineHeight, Colors.mulAlpha(theme.textPrimary, alpha));
            lineY += Fonts.Kind.CAPTION.lineHeight;
        }
    }
}

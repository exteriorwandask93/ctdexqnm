package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Colors;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.ThemeTokens;

/** "FC" brand mark: accent tile (radius 4) with a top highlight. */
public final class GhLogo {
    private static final Identifier MONOGRAM = GlassRenderer.sprite("fc");

    private GhLogo() {
    }

    public static void draw(GhRender r, int x, int y, int size) {
        ThemeTokens t = r.theme();
        GlassRenderer.panel(r.ctx(), x, y, size, size, 4, r.c(t.accent));
        r.ctx().fillGradient(x + 2, y + 1, x + size - 2, y + size / 2, r.c(Colors.pct(0xFFFFFF, 18)), 0x00FFFFFF);
        GlassRenderer.stroke(r.ctx(), x, y, size, size, 4, r.c(Colors.pct(0xFFFFFF, 30)));
        monogram(r.ctx(), x, y, size, size, r.c(t.onAccent));
    }

    public static void monogram(DrawContext context, int x, int y, int w, int h, int color) {
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, MONOGRAM, x + (w - 11) / 2, y + (h - 6) / 2, 11, 6, color);
    }
}

package furrynix.grenadehelper.ui.core;

import net.minecraft.client.gui.DrawContext;

/** Per-frame render state handed to components: context, mouse (blocked = far off-screen), delta, tokens and fade alpha. */
public record GhRender(DrawContext ctx, int mouseX, int mouseY, float dtMs, ThemeTokens theme, GhScreen screen, float alpha) {
    public static final int NO_MOUSE = -100_000;

    /** Applies this frame's fade alpha to a colour. */
    public int c(int argb) {
        return Colors.mulAlpha(argb, alpha);
    }

    public GhRender withAlpha(float multiplier) {
        return new GhRender(ctx, mouseX, mouseY, dtMs, theme, screen, alpha * multiplier);
    }

    public GhRender withoutMouse() {
        return new GhRender(ctx, NO_MOUSE, NO_MOUSE, dtMs, theme, screen, alpha);
    }

    public boolean over(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }
}

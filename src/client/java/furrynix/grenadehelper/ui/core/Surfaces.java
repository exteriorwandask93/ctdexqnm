package furrynix.grenadehelper.ui.core;

import net.minecraft.client.gui.DrawContext;

/**
 * Shared recipes for surfaces so the window, its panels and cards, dialogs, popovers and the HUD info overlay read as
 * one family: a flat fill of the base mode, a 1 px hairline border and a sheen along the top edge. Translucent display
 * mode adds the soft drop shadow glass needs; solid panels sit flush.
 */
public final class Surfaces {
    private static final GuiQuads LINE = GuiQuads.colored();

    private Surfaces() {
    }

    /** Drop shadow plus halo. {@code glow} scales the halo (0 = shadow only). */
    public static void elevation(DrawContext context, ThemeTokens t, GlassRenderer.Shadow kind, int x, int y, int w, int h,
                                 float shadowAlpha, float glow, float alpha) {
        if (glow > 0F && Colors.alpha(t.ambientGlow) > 0) {
            GlassRenderer.shadowTinted(context, kind, x, y, w, h, Colors.mulAlpha(t.ambientGlow, glow * alpha));
        }
        float strength = shadowAlpha * alpha * (t.light ? 0.55F : 1F);
        GlassRenderer.shadowTinted(context, kind, x, y, w, h,
                Colors.withAlpha(t.shadow, Math.round(255F * Math.max(0F, Math.min(1F, strength)))));
    }

    /**
     * A panel of the design language: fill, hairline border and top-edge sheen. Used for the sidebar, the command
     * bar, module cards and config cards.
     */
    public static void panel(DrawContext context, ThemeTokens t, int x, int y, int w, int h, int radius, int fill, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.003F) {
            return;
        }
        if (!t.solid) {
            elevation(context, t, GlassRenderer.Shadow.CARD, x, y, w, h, 0.22F, 0F, alpha);
        }
        GlassRenderer.panel(context, x, y, w, h, radius, Colors.mulAlpha(fill, alpha));
        if (t.borderWidth > 0) {
            GlassRenderer.ring(context, x, y, w, h, radius, Colors.mulAlpha(t.strokeDefault, alpha));
        }
        topSheen(context, t, x + radius + 1, x + w - radius - 1, y, alpha);
    }

    /**
     * Dialog-level surface (modals, the access card). {@code opaqueBase} first lays the shell colour underneath for
     * dialogs that hold dense forms.
     */
    public static void dialog(DrawContext context, ThemeTokens t, int x, int y, int w, int h, int radius, boolean opaqueBase,
                              float alpha) {
        elevation(context, t, GlassRenderer.Shadow.MODAL, x, y, w, h, 0.45F, 1F, alpha);
        if (opaqueBase && !t.solid) {
            GlassRenderer.panel(context, x, y, w, h, radius, Colors.mulAlpha(Colors.withAlpha(t.shell, 242), alpha));
        }
        GlassRenderer.panel(context, x, y, w, h, radius, Colors.mulAlpha(t.modal, alpha));
        GlassRenderer.ring(context, x, y, w, h, radius, Colors.mulAlpha(t.strokeHover, alpha));
        topSheen(context, t, x + radius + 1, x + w - radius - 1, y, alpha);
    }

    /** Popover-level surface (tooltips, toasts, dropdown lists, the colour picker). */
    public static void popover(DrawContext context, ThemeTokens t, int x, int y, int w, int h, int radius, float alpha) {
        elevation(context, t, GlassRenderer.Shadow.POPOVER, x, y, w, h, 0.40F, 0F, alpha);
        GlassRenderer.panel(context, x, y, w, h, radius, Colors.mulAlpha(Colors.withAlpha(t.modal, Math.max(Colors.alpha(t.modal), 244)), alpha));
        GlassRenderer.ring(context, x, y, w, h, radius, Colors.mulAlpha(t.strokeHover, alpha));
        topSheen(context, t, x + radius + 1, x + w - radius - 1, y, alpha);
    }

    /** 1 px sheen on a top border: brightest in the middle, gone at both ends. */
    public static void topSheen(DrawContext context, ThemeTokens t, int x1, int x2, int y, float alpha) {
        if (x2 - x1 < 12 || alpha <= 0.01F) {
            return;
        }
        int rgb = t.innerHighlight & 0xFFFFFF;
        int peak = Colors.withAlpha(rgb, Math.round(Math.min(255F, Colors.alpha(t.innerHighlight) * 2.2F * alpha)));
        float middle = (x1 + x2) / 2F;
        LINE.clear()
                .add(x1, y, middle, y + 1, 0F, 0F, 0F, 0F, rgb, rgb, peak, peak)
                .add(middle, y, x2, y + 1, 0F, 0F, 0F, 0F, peak, peak, rgb, rgb)
                .submit(context);
    }

    /** 1 px accent line that is brightest in the middle and fades out toward both ends. */
    public static void accentLine(DrawContext context, ThemeTokens t, int x1, int x2, int y, float alpha) {
        if (x2 - x1 < 8 || alpha <= 0.01F) {
            return;
        }
        int left = Colors.mulAlpha(Colors.withAlpha(t.accent, Colors.alpha(t.hairline)), alpha);
        int right = Colors.mulAlpha(Colors.withAlpha(t.gradient ? t.accent2 : t.accent, Colors.alpha(t.hairline)), alpha);
        int mid = Colors.mulAlpha(Colors.withAlpha(Colors.mix(left | 0xFF000000, right | 0xFF000000, 0.5), Colors.alpha(t.hairline)), alpha);
        float middle = (x1 + x2) / 2F;
        LINE.clear()
                .add(x1, y, middle, y + 1, 0F, 0F, 0F, 0F, left & 0xFFFFFF, left & 0xFFFFFF, mid, mid)
                .add(middle, y, x2, y + 1, 0F, 0F, 0F, 0F, mid, mid, right & 0xFFFFFF, right & 0xFFFFFF)
                .submit(context);
    }

    /** Soft shade under a header or toolbar: black fading out downward. */
    public static void dropShade(DrawContext context, int x1, int x2, int y, int height, float alpha) {
        context.fillGradient(x1, y, x2, y + height, Colors.withAlpha(0x000000, Math.round(34F * alpha)), 0x00000000);
    }
}

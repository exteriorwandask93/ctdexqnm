package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Gradients;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import net.minecraft.client.gui.DrawContext;

import java.util.function.Supplier;

/**
 * Header call-to-action for an optional update: always an accent gradient fill (even when menu gradients are off),
 * on-accent text and a small notification dot on the top-right corner that softly pulses unless motion is reduced.
 */
public final class GhUpdateButton extends GhButton {
    private static final int DOT = 4;

    public GhUpdateButton(Supplier<String> label, Runnable onClick) {
        super(label, Variant.PRIMARY, onClick);
        icon(Icons.DOWNLOAD);
    }

    @Override
    protected void drawSurface(GhRender r, float hover, float press) {
        if (!active()) {
            super.drawSurface(r, hover, press);
            return;
        }
        ThemeTokens t = r.theme();
        DrawContext ctx = r.ctx();
        Gradients.Spec spec = t.gradient
                ? t.accentGradient()
                : new Gradients.Spec(t.accent, t.accent2, UiSettings.GradientDirection.HORIZONTAL, 0F);
        spec = press > 0.5F ? spec.darker(0.12F) : spec.lighter(0.10F * hover);
        GlassRenderer.glow(ctx, x, y, w, h, r.c(Colors.mulAlpha(t.accentGlow, 0.45F + 0.55F * hover * (1F - press))));
        Gradients.panel(ctx, x, y, w, h, 6, spec.mulAlpha(r.alpha()));
        ctx.fillGradient(x + 3, y + 1, x + w - 3, y + h / 2, r.c(Colors.pct(0xFFFFFF, 14)), 0x00FFFFFF);
        GlassRenderer.stroke(ctx, x, y, w, h, 6, r.c(Colors.pct(0xFFFFFF, 34)));
    }

    @Override
    public void render(GhRender r) {
        super.render(r);
        if (!visible()) {
            return;
        }
        ThemeTokens t = r.theme();
        float pulse = AnimClock.reduceMotion() ? 1F : 0.75F + 0.25F * (float) Math.sin(AnimClock.now() / 260.0);
        int dx = x + w - DOT - 1;
        int dy = y + 1;
        // Dark outline keeps the dot readable on any accent colour.
        r.ctx().fill(dx - 1, dy - 1, dx + DOT + 1, dy + DOT + 1, r.c(Colors.pct(0x0A0E15, 80)));
        r.ctx().fill(dx, dy, dx + DOT, dy + DOT, r.c(Colors.mulAlpha(t.warning, pulse)));
    }

    @Override
    protected int textColor(ThemeTokens t) {
        return active() ? t.onAccent : super.textColor(t);
    }
}

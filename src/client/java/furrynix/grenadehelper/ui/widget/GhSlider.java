package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Gradients;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tween;
import net.minecraft.client.input.KeyInput;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;

/**
 * Slider: a thin 2 px track with a crisp 8 px circular thumb; ←/→ step, Shift ×10. The value is shown as a rounded
 * pill, either at the right end of the slider or, when {@link #externalValue()} is set, by the row that hosts it.
 */
public class GhSlider extends GhComponent {
    private static final int VALUE_W = 44;
    private static final int THUMB = 8;
    private final double min;
    private final double max;
    private final double step;
    private final DoubleSupplier getter;
    private final DoubleConsumer setter;
    private final DoubleFunction<String> format;
    private boolean dragging;
    private boolean valueInside = true;
    private final Tween thumbHover = new Tween(0F);

    public GhSlider(double min, double max, double step, DoubleSupplier getter, DoubleConsumer setter, DoubleFunction<String> format) {
        this.min = min;
        this.max = max;
        this.step = step;
        this.getter = getter;
        this.setter = setter;
        this.format = format;
    }

    /** The hosting row draws the value pill; the track then spans the whole width. */
    public GhSlider externalValue() {
        valueInside = false;
        return this;
    }

    /** Current value as the pill shows it. */
    public String valueText() {
        return format.apply(getter.getAsDouble());
    }

    /** Rounded value pill, right-aligned at {@code right}; returns its width. */
    public static int drawPill(GhRender r, String text, int right, int y, int h, boolean enabled) {
        ThemeTokens t = r.theme();
        int pw = Fonts.width(text, Fonts.Kind.MONO) + 10;
        int ph = Math.min(12, h);
        int py = y + (h - ph) / 2;
        GlassRenderer.panel(r.ctx(), right - pw, py, pw, ph, 5, r.c(t.tint(9)));
        Fonts.drawCenteredBoth(r.ctx(), text, Fonts.Kind.MONO, right - pw, py, pw, ph, r.c(enabled ? t.textPrimary : t.textDisabled));
        return pw;
    }

    private int trackX() {
        return x + THUMB / 2;
    }

    private int trackW() {
        return Math.max(10, valueInside ? w - VALUE_W - THUMB - 6 : w - THUMB);
    }

    private double snap(double value) {
        double snapped = Math.round((value - min) / step) * step + min;
        return Math.max(min, Math.min(max, snapped));
    }

    private void setFromMouse(double mx) {
        double t = (mx - trackX()) / (double) trackW();
        setter.accept(snap(min + Math.max(0, Math.min(1, t)) * (max - min)));
    }

    @Override
    public boolean isFocusable() {
        return true;
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        if (!mouse.left() || !enabled) {
            return false;
        }
        requestFocus();
        if (mouse.x() < trackX() + trackW() + 6) {
            dragging = true;
            setFromMouse(mouse.x());
            screen().captureMouse(this);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(GhMouse mouse, double dx, double dy) {
        if (dragging) {
            setFromMouse(mouse.x());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(GhMouse mouse) {
        dragging = false;
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        double delta = input.hasShift() ? step * 10 : step;
        if (input.isLeft()) {
            setter.accept(snap(getter.getAsDouble() - delta));
            return true;
        }
        if (input.isRight()) {
            setter.accept(snap(getter.getAsDouble() + delta));
            return true;
        }
        return false;
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        trackHover(r);
        double value = getter.getAsDouble();
        float frac = (float) ((value - min) / (max - min));
        frac = Math.max(0F, Math.min(1F, frac));
        int tx = trackX();
        int tw = trackW();
        int cy = y + h / 2;
        r.ctx().fill(tx, cy - 1, tx + tw, cy + 1, r.c(t.tint(15)));
        int fillW = Math.round(tw * frac);
        if (fillW > 0) {
            if (enabled && t.gradient) {
                Gradients.panel(r.ctx(), tx, cy - 1, fillW, 2, 0, t.accentGradient().mulAlpha(r.alpha()));
            } else {
                r.ctx().fill(tx, cy - 1, tx + fillW, cy + 1, r.c(enabled ? t.accent : t.textDisabled));
            }
        }
        int thumbX = tx + fillW - THUMB / 2;
        boolean overThumb = r.over(thumbX - 4, cy - 8, 16, 16);
        float th = thumbHover.toggle(overThumb || dragging, 120F, 160F, Easing.OUT_QUAD);
        if (enabled && contains(r.mouseX(), r.mouseY())) {
            r.screen().requestPointer();
        }
        if (th > 0.01F) {
            GlassRenderer.panel(r.ctx(), thumbX - 2, cy - THUMB / 2 - 2, THUMB + 4, THUMB + 4, 6, r.c(Colors.mulAlpha(t.accentSoft, th)));
        }
        // Thumb: the page colour inside a client-colour ring, so it reads on both obsidian and paper.
        GlassRenderer.panel(r.ctx(), thumbX, cy - THUMB / 2, THUMB, THUMB, 4, r.c(enabled ? t.accent : t.textDisabled));
        GlassRenderer.panel(r.ctx(), thumbX + 2, cy - THUMB / 2 + 2, THUMB - 4, THUMB - 4, 2,
                r.c(Colors.mix(t.light ? 0xFFFFFFFF : 0xFF0B0B0D, enabled ? t.accent : t.textDisabled, 0.25F * th)));
        if (valueInside) {
            String label = format.apply(value);
            drawPill(r, label, x + w, y, h, enabled);
        }
        if (dragging) {
            r.screen().requestTooltip(this, format.apply(value));
        }
        GlassRenderer.focusRing(r.ctx(), tx - 2, cy - 5, tw + 4, 10, 5, t, focusAnim.value() * r.alpha());
    }
}

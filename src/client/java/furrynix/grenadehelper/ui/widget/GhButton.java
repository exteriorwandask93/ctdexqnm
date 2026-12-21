package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Gradients;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.Tween;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Button per §3.4/§5.1: primary, secondary, ghost and danger variants; danger can require a two-step arm. */
public class GhButton extends GhComponent {
    public enum Variant { PRIMARY, SECONDARY, GHOST, DANGER }

    private final Supplier<String> label;
    private Variant variant;
    private Icons icon;
    private Runnable onClick;
    private long armTimeoutMs;
    private String confirmKey;
    private long armedAt = -1L;
    private boolean pressed;
    private BooleanSupplier enabledWhen;
    private Supplier<String> disabledReason;
    private boolean busy;
    private Integer dotColor;
    private final Tween pressAnim = new Tween(0F);
    private final Tween armAnim = new Tween(0F);

    public GhButton(Supplier<String> label, Variant variant, Runnable onClick) {
        this.label = label;
        this.variant = variant;
        this.onClick = onClick;
    }

    public static GhButton of(String key, Variant variant, Runnable onClick) {
        return new GhButton(() -> Tr.t(key), variant, onClick);
    }

    public GhButton icon(Icons value) {
        this.icon = value;
        return this;
    }

    public GhButton dot(Integer color) {
        this.dotColor = color;
        return this;
    }

    /** Danger confirm: first activation arms ("Confirm?") for 2500 ms, second activation runs the action. */
    public GhButton twoStep() {
        return twoStep(2500L, "fc.ui.common.confirm");
    }

    public GhButton twoStep(long timeoutMs, String promptKey) {
        armTimeoutMs = timeoutMs;
        confirmKey = promptKey;
        return this;
    }

    public GhButton enabledWhen(BooleanSupplier condition, Supplier<String> reason) {
        this.enabledWhen = condition;
        this.disabledReason = reason;
        return this;
    }

    public GhButton variant(Variant value) {
        this.variant = value;
        return this;
    }

    public void setBusy(boolean value) {
        busy = value;
    }

    public void setOnClick(Runnable value) {
        onClick = value;
    }

    /** Label width plus 10 px padding each side, icon and dot. */
    public int preferredWidth() {
        String text = label == null ? "" : label.get();
        int width = 20 + Fonts.width(text, Fonts.Kind.BODY);
        if (icon != null) {
            width += 8 + (text == null || text.isEmpty() ? 0 : 4);
        }
        if (dotColor != null) {
            width += 8;
        }
        return Math.max(text == null || text.isEmpty() ? 20 : 48, width);
    }

    public boolean armed() {
        return armedAt >= 0 && AnimClock.now() - armedAt < armTimeoutMs;
    }

    public void disarm() {
        armedAt = -1L;
    }

    protected boolean active() {
        return enabled && !busy && (enabledWhen == null || enabledWhen.getAsBoolean());
    }

    @Override
    public boolean isFocusable() {
        return true;
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        if (!mouse.left()) {
            return false;
        }
        requestFocus();
        if (!active()) {
            return true;
        }
        pressed = true;
        pressAnim.animateTo(1F, 70F, Easing.OUT_QUAD);
        screen().captureMouse(this);
        return true;
    }

    @Override
    public boolean mouseReleased(GhMouse mouse) {
        boolean wasPressed = pressed;
        pressed = false;
        pressAnim.animateTo(0F, 120F, Easing.OUT_CUBIC);
        if (wasPressed && contains(mouse.x(), mouse.y()) && active()) {
            activate();
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.isEnterOrSpace() && active()) {
            pressAnim.restart(1F, 0F, 120F, Easing.OUT_CUBIC);
            activate();
            return true;
        }
        return false;
    }

    public void activate() {
        if (armTimeoutMs > 0 && !armed()) {
            armedAt = AnimClock.now();
            armAnim.restart(1F, 0F, armTimeoutMs, Easing.LINEAR);
            return;
        }
        armedAt = -1L;
        if (onClick != null) {
            onClick.run();
        }
    }

    @Override
    public void onFocusChanged(boolean focused) {
        if (!focused) {
            armedAt = -1L;
        }
    }

    @Override
    public void render(GhRender r) {
        String text = armed() ? Tr.t(confirmKey) : label == null ? null : label.get();
        if (!active() && contains(r.mouseX(), r.mouseY()) && disabledReason != null) {
            String reason = disabledReason.get();
            if (reason != null && !reason.isEmpty()) {
                r.screen().requestTooltip(this, reason);
            }
        }
        float hover = active() ? trackHover(r) : hoverAnim.toggle(false, 120F, 160F, Easing.OUT_QUAD);
        if (!active()) {
            focusAnim.toggle(isFocused() && r.screen().keyboardFocusVisible(), 100F, 100F, Easing.OUT_QUAD);
        }
        if (active() && contains(r.mouseX(), r.mouseY())) {
            r.screen().requestPointer();
        }
        float press = pressAnim.value();
        DrawContext ctx = r.ctx();
        var matrices = ctx.getMatrices();
        float scale = 1F - 0.03F * press;
        matrices.pushMatrix();
        if (scale != 1F) {
            matrices.translate(x + w / 2F, y + h / 2F);
            matrices.scale(scale, scale);
            matrices.translate(-(x + w / 2F), -(y + h / 2F));
        }
        drawSurface(r, hover, press);
        drawContent(r, text);
        matrices.popMatrix();
        GlassRenderer.focusRing(ctx, x, y, w, h, 6, r.theme(), focusAnim.value() * r.alpha());
    }

    protected void drawSurface(GhRender r, float hover, float press) {
        ThemeTokens t = r.theme();
        DrawContext ctx = r.ctx();
        boolean on = active();
        boolean armedNow = armed();
        switch (armedNow ? Variant.DANGER : variant) {
            case PRIMARY -> {
                if (!on) {
                    GlassRenderer.panel(ctx, x, y, w, h, 6, r.c(t.ghost));
                    return;
                }
                int base = press > 0.5F ? t.accentPressed : Colors.mix(t.accent, t.accentHover, hover);
                if (hover > 0.01F) {
                    GlassRenderer.glow(ctx, x, y, w, h, r.c(Colors.mulAlpha(t.accentGlow, hover * (1F - press))));
                }
                if (t.gradient) {
                    Gradients.Spec spec = t.accentGradient();
                    spec = press > 0.5F ? spec.darker(0.12F) : spec.lighter(0.10F * hover);
                    Gradients.panel(ctx, x, y, w, h, 6, spec.mulAlpha(r.alpha()));
                } else {
                    GlassRenderer.panel(ctx, x, y, w, h, 6, r.c(base));
                }
                ctx.fillGradient(x + 3, y + 1, x + w - 3, y + h / 2, r.c(Colors.pct(0xFFFFFF, 10)), 0x00FFFFFF);
                ctx.fillGradient(x + 3, y + h / 2, x + w - 3, y + h - 1, 0x00000000, r.c(Colors.pct(0x000000, 10)));
                GlassRenderer.stroke(ctx, x, y, w, h, 6, r.c(Colors.pct(0xFFFFFF, 28)));
            }
            case SECONDARY, GHOST -> {
                if (!on) {
                    GlassRenderer.panel(ctx, x, y, w, h, 6, r.c(Colors.mulAlpha(t.ghost, 0.5F)));
                    return;
                }
                boolean ghost = variant == Variant.GHOST;
                int fill = press > 0.5F ? t.ghostPressed : Colors.mix(ghost ? 0x00FFFFFF : t.ghost, t.ghostHover, hover);
                GlassRenderer.panel(ctx, x, y, w, h, 6, r.c(fill));
                int stroke = Colors.mix(ghost ? t.strokeDefault & 0xFFFFFF : t.strokeDefault, t.strokeHover, hover);
                GlassRenderer.stroke(ctx, x, y, w, h, 6, r.c(Colors.mulAlpha(stroke, Math.max(0.3F, t.specular))));
            }
            case DANGER -> {
                if (!on) {
                    GlassRenderer.panel(ctx, x, y, w, h, 6, r.c(t.ghost));
                    return;
                }
                if (armedNow) {
                    GlassRenderer.panel(ctx, x, y, w, h, 6, r.c(t.danger));
                    int barW = Math.round((w - 8) * armAnim.value());
                    ctx.fill(x + 4, y + h - 3, x + 4 + barW, y + h - 2, r.c(Colors.pct(0x0A0E15, 60)));
                    return;
                }
                int pct = press > 0.5F ? 30 : Math.round(14 + 8 * hover);
                GlassRenderer.panel(ctx, x, y, w, h, 6, r.c(Colors.pct(t.danger, pct)));
                GlassRenderer.stroke(ctx, x, y, w, h, 6, r.c(Colors.pct(t.danger, 45)));
            }
        }
    }

    protected int textColor(ThemeTokens t) {
        if (!active()) {
            return t.textDisabled;
        }
        if (armed()) {
            return 0xFF0A0E15;
        }
        return switch (variant) {
            case PRIMARY -> t.onAccent;
            case DANGER -> t.dangerText;
            default -> t.textPrimary;
        };
    }

    protected void drawContent(GhRender r, String text) {
        ThemeTokens t = r.theme();
        int color = r.c(textColor(t));
        int iconSize = h >= 20 ? 8 : 8;
        boolean hasText = text != null && !text.isEmpty();
        int dotW = dotColor != null ? 8 : 0;
        int available = w - 12 - (icon != null ? iconSize + (hasText ? 4 : 0) : 0) - dotW;
        String shown = hasText ? Fonts.ellipsize(text, Fonts.Kind.BODY, Math.max(0, available)) : "";
        if (hasText && !shown.equals(text) && contains(r.mouseX(), r.mouseY())) {
            r.screen().requestTooltip(this, text);
        }
        int contentW = (icon != null ? iconSize : 0) + (icon != null && hasText ? 4 : 0) + Fonts.width(shown, Fonts.Kind.BODY) + dotW;
        int cx = x + (w - contentW) / 2;
        if (dotColor != null) {
            r.ctx().fill(cx, y + h / 2 - 2, cx + 4, y + h / 2 + 2, r.c(active() ? dotColor : Colors.mulAlpha(dotColor, 0.35F)));
            cx += dotW;
        }
        if (busy) {
            Icons.spinner(r.ctx(), cx, y + (h - iconSize) / 2, iconSize, color);
            cx += iconSize + 4;
        } else if (icon != null) {
            icon.draw(r.ctx(), cx, y + (h - iconSize) / 2, iconSize, color);
            cx += iconSize + (hasText ? 4 : 0);
        }
        if (hasText) {
            Fonts.drawCentered(r.ctx(), shown, Fonts.Kind.BODY, cx, y, h, color);
        }
    }
}

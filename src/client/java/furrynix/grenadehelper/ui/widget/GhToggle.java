package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Gradients;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tween;
import net.minecraft.client.input.KeyInput;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Pill switch: track 22×12 r6, knob 8×8 inset 2, 10 px travel on a spring (240 ms), filled with the client colour while on;
 * the knob stretches to 10 px while pressed.
 */
public class GhToggle extends GhComponent {
    public static final int TRACK_W = 22;
    public static final int TRACK_H = 12;

    private final BooleanSupplier getter;
    private final Consumer<Boolean> setter;
    private final Tween knob;
    private final Tween pressAnim = new Tween(0F);
    private boolean pressed;

    public GhToggle(BooleanSupplier getter, Consumer<Boolean> setter) {
        this.getter = getter;
        this.setter = setter;
        this.knob = new Tween(getter.getAsBoolean() ? 1F : 0F);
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
        pressed = true;
        pressAnim.animateTo(1F, 70F, Easing.OUT_QUAD);
        screen().captureMouse(this);
        return true;
    }

    @Override
    public boolean mouseReleased(GhMouse mouse) {
        pressAnim.animateTo(0F, 120F, Easing.OUT_CUBIC);
        if (pressed && contains(mouse.x(), mouse.y())) {
            flip();
        }
        pressed = false;
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.isEnterOrSpace() && enabled) {
            flip();
            return true;
        }
        return false;
    }

    private void flip() {
        setter.accept(!getter.getAsBoolean());
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        float hover = trackHover(r);
        if (enabled && contains(r.mouseX(), r.mouseY())) {
            r.screen().requestPointer();
        }
        boolean on = getter.getAsBoolean();
        float k = knob.animateTo(on ? 1F : 0F, 240F, Easing.SPRING).value();
        float alpha = enabled ? 1F : 0.4F;
        int tx = x + (w - TRACK_W) / 2;
        int ty = y + (h - TRACK_H) / 2;
        float lit = Math.max(0F, Math.min(1F, k));
        // Pill switch: a quiet well while off, the client colour while on; the knob takes the contrasting ink.
        int offTrack = t.tint(13 + 5 * hover);
        if (t.gradient) {
            GlassRenderer.panel(r.ctx(), tx, ty, TRACK_W, TRACK_H, 6, r.c(Colors.mulAlpha(offTrack, alpha * (1F - lit))));
            Gradients.panel(r.ctx(), tx, ty, TRACK_W, TRACK_H, 6,
                    t.accentGradient().mulAlpha(lit * (1F - 0.12F * (1F - hover)) * alpha * r.alpha()));
        } else {
            int onTrack = Colors.mulAlpha(t.accent, 1F - 0.12F * (1F - hover));
            GlassRenderer.panel(r.ctx(), tx, ty, TRACK_W, TRACK_H, 6, r.c(Colors.mulAlpha(Colors.mix(offTrack, onTrack, lit), alpha)));
        }
        GlassRenderer.ring(r.ctx(), tx, ty, TRACK_W, TRACK_H, 6, r.c(Colors.mulAlpha(t.strokeHover, alpha * (1F - lit))));
        int knobW = 8 + Math.round(2 * pressAnim.value());
        int travel = TRACK_W - 4 - knobW;
        int kx = tx + 2 + Math.round(travel * k);
        int knobColor = Colors.mix(t.textSecondary, t.gradient ? 0xFFFFFFFF : t.onAccent, lit);
        GlassRenderer.panel(r.ctx(), kx, ty + 2, knobW, 8, 4, r.c(Colors.mulAlpha(knobColor, alpha)));
        GlassRenderer.focusRing(r.ctx(), tx, ty, TRACK_W, TRACK_H, 6, t, focusAnim.value() * r.alpha());
    }
}

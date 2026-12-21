package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tween;
import net.minecraft.client.input.KeyInput;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** 16×16 r4 swatch; opens {@link GhColorPicker}. Presses scale to 0.94; colour changes lerp over 120 ms. */
public class GhColorSwatch extends GhComponent {
    private final IntSupplier getter;
    private final IntConsumer setter;
    private final int resetColor;
    private final Tween pressAnim = new Tween(0F);
    private int shownColor;
    private int fromColor;
    private final Tween colorAnim = new Tween(1F);
    private GhColorPicker picker;

    public GhColorSwatch(IntSupplier getter, IntConsumer setter, int resetColor) {
        this.getter = getter;
        this.setter = setter;
        this.resetColor = resetColor;
        this.shownColor = getter.getAsInt();
        this.fromColor = shownColor;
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
        pressAnim.restart(1F, 0F, 190F, Easing.OUT_CUBIC);
        open();
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.isEnterOrSpace()) {
            open();
            return true;
        }
        return false;
    }

    public void open() {
        if (picker != null && screen().hasLayer(picker)) {
            return;
        }
        picker = new GhColorPicker(getter.getAsInt(), resetColor, setter, this);
        int sw = screen().width;
        int sh = screen().height;
        int px = Math.min(x, sw - GhColorPicker.WIDTH - 4);
        int py = y + h + 4;
        if (py + GhColorPicker.HEIGHT > sh - 4) {
            py = Math.max(4, y - GhColorPicker.HEIGHT - 4);
        }
        picker.setBounds(px, py, GhColorPicker.WIDTH, GhColorPicker.HEIGHT);
        GhColorPicker opened = picker;
        screen().pushPopover(picker, opened::commit);
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        float hover = trackHover(r);
        if (enabled && contains(r.mouseX(), r.mouseY())) {
            r.screen().requestPointer();
        }
        int target = getter.getAsInt() | 0xFF000000;
        if (target != shownColor && colorAnim.target() == 1F && !colorAnim.running()) {
            fromColor = shownColor;
            shownColor = target;
            colorAnim.restart(0F, 1F, 120F, Easing.LINEAR);
        } else if (target != shownColor) {
            fromColor = Colors.mix(fromColor, shownColor, colorAnim.value());
            shownColor = target;
            colorAnim.restart(0F, 1F, 120F, Easing.LINEAR);
        }
        int color = Colors.mix(fromColor, shownColor, colorAnim.value());
        float scale = 1F - 0.06F * pressAnim.value();
        var matrices = r.ctx().getMatrices();
        matrices.pushMatrix();
        matrices.translate(x + w / 2F, y + h / 2F);
        matrices.scale(scale, scale);
        matrices.translate(-(x + w / 2F), -(y + h / 2F));
        GlassRenderer.panel(r.ctx(), x, y, w, h, 4, r.c(enabled ? color : Colors.mulAlpha(color, 0.4F)));
        GlassRenderer.ring(r.ctx(), x, y, w, h, 4, r.c(Colors.pct(0xFFFFFF, 20 + Math.round(25 * hover))));
        if (hover > 0.01F) {
            GlassRenderer.ring(r.ctx(), x - 1, y - 1, w + 2, h + 2, 5, r.c(Colors.pct(0xFFFFFF, Math.round(20 * hover))));
        }
        matrices.popMatrix();
        boolean open = picker != null && r.screen().hasLayer(picker);
        if (focusAnim.value() > 0.01F || open) {
            GlassRenderer.glow(r.ctx(), x, y, w, h, r.c(Colors.mulAlpha(t.accentGlow, Math.max(focusAnim.value(), open ? 1F : 0F))));
            GlassRenderer.focusRing(r.ctx(), x, y, w, h, 4, t, Math.max(focusAnim.value(), open ? 1F : 0F) * r.alpha());
        }
    }
}

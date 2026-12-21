package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhContainer;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;

import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * Colour picker popover 140×176: SV field 120×80, hue strip 120×8, hex field 70×18, preview 18×18, reset, 8 presets.
 * Drags apply live; Esc reverts to the original colour; Enter or an outside click commits.
 */
public class GhColorPicker extends GhContainer {
    public static final int WIDTH = 140;
    public static final int HEIGHT = 176;
    public static final int[] PRESETS = {0xFF47D7FF, 0xFFFFFFFF, 0xFFFF8A24, 0xFFFF3D3D, 0xFF43FF78, 0xFFB07CFF, 0xFFFFD84D, 0xFFFF5CC8};

    private static final int PAD = 10;
    private static final int SV_W = 120;
    private static final int SV_H = 80;
    private static final int HUE_H = 8;

    private final int original;
    private final int resetColor;
    private final IntConsumer setter;
    private final GhColorSwatch owner;
    private final GhTextField hexField;
    private final GhButton resetButton;
    private float hue;
    private float sat;
    private float val;
    private int dragging;
    private boolean cancelled;

    public GhColorPicker(int initial, int resetColor, IntConsumer setter, GhColorSwatch owner) {
        this.original = initial | 0xFF000000;
        this.resetColor = resetColor | 0xFF000000;
        this.setter = setter;
        this.owner = owner;
        float[] hsv = Colors.toHsv(original);
        hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        hexField = add(new GhTextField()
                .maxLength(9)
                .clearButton(false)
                .placeholder(() -> "#RRGGBB")
                .filter(s -> s.toUpperCase(Locale.ROOT).replaceAll("[^#0-9A-F]", ""))
                .onChange(this::onHexChanged)
                .onSubmit(value -> commitAndClose()));
        hexField.setText(UiSettings.toHex(original));
        resetButton = add(GhButton.of("fc.ui.common.reset", GhButton.Variant.GHOST, () -> applyColor(this.resetColor, true)));
    }

    @Override
    public void layout() {
        int hy = y + PAD + SV_H + 6 + HUE_H + 8;
        hexField.setBounds(x + PAD, hy, 70, 18);
        resetButton.setBounds(x + PAD + 70 + 4 + 18 + 4, hy, WIDTH - PAD * 2 - 70 - 8 - 18, 18);
    }

    private int current() {
        return Colors.fromHsv(hue, sat, val);
    }

    private void onHexChanged(String value) {
        if (UiSettings.isValidHex(value) && value.replace("#", "").length() >= 6) {
            int parsed = UiSettings.parseColor(value, original) | 0xFF000000;
            float[] hsv = Colors.toHsv(parsed);
            hue = hsv[0];
            sat = hsv[1];
            val = hsv[2];
            hexField.setState(GhTextField.State.IDLE, null);
            setter.accept(parsed);
        } else if (value.replace("#", "").length() == 3 && UiSettings.isValidHex(value)) {
            int parsed = UiSettings.parseColor(value, original) | 0xFF000000;
            float[] hsv = Colors.toHsv(parsed);
            hue = hsv[0];
            sat = hsv[1];
            val = hsv[2];
            setter.accept(parsed);
        }
    }

    private void applyColor(int color, boolean updateHex) {
        float[] hsv = Colors.toHsv(color);
        hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        if (updateHex) {
            hexField.setText(UiSettings.toHex(color));
        }
        setter.accept(color | 0xFF000000);
    }

    private void updateFromHsv() {
        int color = current();
        hexField.setText(UiSettings.toHex(color));
        setter.accept(color);
    }

    /** Outside click / dismiss: keep the live colour unless Esc cancelled. */
    public void commit() {
        if (cancelled) {
            setter.accept(original);
        } else if (!UiSettings.isValidHex(hexField.text())) {
            setter.accept(current());
        }
    }

    private void commitAndClose() {
        if (!UiSettings.isValidHex(hexField.text())) {
            hexField.setState(GhTextField.State.ERROR, Tr.t("fc.ui.picker.invalid"));
            return;
        }
        screen().closeLayer(this);
        owner.requestFocus();
    }

    @Override
    public boolean isFocusable() {
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.isEscape()) {
            cancelled = true;
            setter.accept(original);
            screen().closeLayer(this);
            owner.requestFocus();
            return true;
        }
        if (input.isEnter()) {
            commitAndClose();
            return true;
        }
        return false;
    }

    private boolean inSv(double mx, double my) {
        return mx >= x + PAD && mx < x + PAD + SV_W && my >= y + PAD && my < y + PAD + SV_H;
    }

    private boolean inHue(double mx, double my) {
        int hy = y + PAD + SV_H + 6;
        return mx >= x + PAD && mx < x + PAD + SV_W && my >= hy - 2 && my < hy + HUE_H + 2;
    }

    private int presetsY() {
        return y + HEIGHT - PAD - 12;
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        if (super.mouseClicked(mouse)) {
            return true;
        }
        if (!mouse.left()) {
            return true;
        }
        if (inSv(mouse.x(), mouse.y())) {
            dragging = 1;
            dragTo(mouse.x(), mouse.y());
            screen().captureMouse(this);
        } else if (inHue(mouse.x(), mouse.y())) {
            dragging = 2;
            dragTo(mouse.x(), mouse.y());
            screen().captureMouse(this);
        } else {
            int py = presetsY();
            for (int i = 0; i < PRESETS.length; i++) {
                int px = x + PAD + i * 15;
                if (mouse.x() >= px && mouse.x() < px + 12 && mouse.y() >= py && mouse.y() < py + 12) {
                    applyColor(PRESETS[i], true);
                }
            }
            screen().focusComponent(this);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(GhMouse mouse, double dx, double dy) {
        if (dragging != 0) {
            dragTo(mouse.x(), mouse.y());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(GhMouse mouse) {
        dragging = 0;
        return true;
    }

    private void dragTo(double mx, double my) {
        if (dragging == 1) {
            sat = (float) Math.max(0, Math.min(1, (mx - (x + PAD)) / (SV_W - 1)));
            val = (float) (1 - Math.max(0, Math.min(1, (my - (y + PAD)) / (SV_H - 1))));
        } else if (dragging == 2) {
            hue = (float) Math.max(0, Math.min(0.9999, (mx - (x + PAD)) / (SV_W - 1)));
        }
        updateFromHsv();
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        DrawContext ctx = r.ctx();
        Surfaces.popover(ctx, t, x, y, w, h, 8, r.alpha());

        int sx = x + PAD;
        int sy = y + PAD;
        for (int i = 0; i < SV_W; i++) {
            float s = i / (float) (SV_W - 1);
            int top = Colors.fromHsv(hue, s, 1F);
            ctx.fillGradient(sx + i, sy, sx + i + 1, sy + SV_H, r.c(top), r.c(0xFF000000));
        }
        GlassRenderer.ring(ctx, sx - 1, sy - 1, SV_W + 2, SV_H + 2, 3, r.c(Colors.pct(0xFFFFFF, 16)));
        int mx = sx + Math.round(sat * (SV_W - 1));
        int my = sy + Math.round((1 - val) * (SV_H - 1));
        GlassRenderer.ring(ctx, mx - 4, my - 4, 8, 8, 4, r.c(0xFFFFFFFF));
        GlassRenderer.ring(ctx, mx - 5, my - 5, 10, 10, 5, r.c(Colors.pct(0x000000, 50)));

        int hy = sy + SV_H + 6;
        for (int i = 0; i < SV_W; i++) {
            ctx.fill(sx + i, hy, sx + i + 1, hy + HUE_H, r.c(Colors.fromHsv(i / (float) SV_W, 1F, 1F)));
        }
        int hx = sx + Math.round(hue * (SV_W - 1));
        ctx.fill(hx - 2, hy - 2, hx + 2, hy + HUE_H + 2, r.c(Colors.pct(0x000000, 50)));
        ctx.fill(hx - 1, hy - 1, hx + 1, hy + HUE_H + 1, r.c(0xFFFFFFFF));
        if (r.over(sx, sy, SV_W, hy + HUE_H - sy)) {
            r.screen().requestCursor(net.minecraft.client.gui.cursor.StandardCursors.CROSSHAIR);
        }

        int pvx = x + PAD + 70 + 4;
        int pvy = y + PAD + SV_H + 6 + HUE_H + 8;
        GlassRenderer.panel(ctx, pvx, pvy, 18, 18, 4, r.c(current()));
        GlassRenderer.ring(ctx, pvx, pvy, 18, 18, 4, r.c(Colors.pct(0xFFFFFF, 20)));

        int py = presetsY();
        for (int i = 0; i < PRESETS.length; i++) {
            int px = x + PAD + i * 15;
            boolean hovered = r.over(px, py, 12, 12);
            if (hovered) {
                r.screen().requestPointer();
            }
            GlassRenderer.panel(ctx, px, py, 12, 12, 3, r.c(PRESETS[i]));
            GlassRenderer.ring(ctx, px, py, 12, 12, 3, r.c(Colors.pct(0xFFFFFF, hovered ? 50 : 20)));
            if ((PRESETS[i] | 0xFF000000) == current()) {
                GlassRenderer.ring(ctx, px - 2, py - 2, 16, 16, 4, r.c(t.focus));
            }
        }
        Fonts.draw(ctx, Tr.t("fc.ui.picker.hex"), Fonts.Kind.CAPTION, x + PAD, pvy + 22, r.c(t.textTertiary));
        renderChildren(r);
    }
}

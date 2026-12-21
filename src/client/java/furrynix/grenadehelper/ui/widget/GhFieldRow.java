package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhContainer;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.ThemeTokens;

import java.util.function.Supplier;

/**
 * One setting inside a module card. Inline rows put the label on the left and a small control (switch, swatch,
 * button) on the right; stacked rows put the label on a title line, with an optional rounded value pill at its right
 * end, and the control (slider, segmented control, accordion) on the full width below.
 */
public final class GhFieldRow extends GhContainer implements GhSized {
    private static final int TITLE_H = 12;
    private static final int GAP = 2;
    private final Supplier<String> label;
    private final GhComponent control;
    private final boolean stacked;
    private final int controlW;
    private final int controlH;
    private Supplier<String> value;

    private GhFieldRow(Supplier<String> label, GhComponent control, boolean stacked, int controlW, int controlH) {
        this.label = label;
        this.control = add(control);
        this.stacked = stacked;
        this.controlW = controlW;
        this.controlH = controlH;
    }

    public static GhFieldRow inline(Supplier<String> label, GhComponent control, int controlW, int controlH) {
        return new GhFieldRow(label, control, false, controlW, controlH);
    }

    public static GhFieldRow stacked(Supplier<String> label, GhComponent control, int controlH) {
        return new GhFieldRow(label, control, true, -1, controlH);
    }

    /** Stacked slider row: the slider's value moves into the pill on the title line. */
    public static GhFieldRow slider(Supplier<String> label, GhSlider slider) {
        GhFieldRow row = stacked(label, slider.externalValue(), 12);
        row.value = slider::valueText;
        return row;
    }

    /** Text shown in the pill at the right end of the title line. */
    public GhFieldRow value(Supplier<String> text) {
        value = text;
        return this;
    }

    public String labelText() {
        return label.get();
    }

    public GhComponent control() {
        return control;
    }

    private int controlHeight(int width) {
        return control instanceof GhSized sized ? sized.heightFor(width) : controlH;
    }

    @Override
    public int heightFor(int width) {
        return stacked ? TITLE_H + GAP + controlHeight(width) : Math.max(16, controlH + 2);
    }

    @Override
    public void layout() {
        if (stacked) {
            control.setBounds(x, y + TITLE_H + GAP, w, Math.max(0, h - TITLE_H - GAP));
        } else {
            int cw = Math.min(controlW, Math.max(0, w - 40));
            int ch = Math.min(controlH, h);
            control.setBounds(x + w - cw, y + (h - ch) / 2, cw, ch);
        }
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        int ink = control.enabled() ? t.textPrimary : t.textDisabled;
        String text = label.get();
        if (stacked) {
            int right = x + w;
            if (value != null) {
                String shown = value.get();
                if (shown != null && !shown.isEmpty()) {
                    right -= GhSlider.drawPill(r, shown, x + w, y, TITLE_H, control.enabled()) + 4;
                }
            }
            String shown = Fonts.ellipsize(text, Fonts.Kind.BODY, right - x);
            if (!shown.equals(text) && r.over(x, y, right - x, TITLE_H)) {
                r.screen().requestTooltip(this, text);
            }
            Fonts.drawCentered(r.ctx(), shown, Fonts.Kind.BODY, x, y, TITLE_H, r.c(ink));
        } else {
            int room = control.x() - x - 6;
            String shown = Fonts.ellipsize(text, Fonts.Kind.BODY, room);
            if (!shown.equals(text) && r.over(x, y, room, h)) {
                r.screen().requestTooltip(this, text);
            }
            Fonts.drawCentered(r.ctx(), shown, Fonts.Kind.BODY, x, y, h, r.c(ink));
        }
        renderChildren(r);
    }
}

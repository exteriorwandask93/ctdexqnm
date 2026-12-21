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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Segmented control: outer radius 6, sliding inner indicator radius 4 (160 ms outCubic), optional 4×4 colour dots. */
public class GhSegmented<T> extends GhComponent {
    public record Option<T>(T value, Supplier<String> label, Integer dot) {
    }

    private final List<Option<T>> options = new ArrayList<>();
    private final Supplier<T> getter;
    private final Consumer<T> setter;
    private final Tween indicatorX = new Tween(-1F);
    private final Tween indicatorW = new Tween(0F);
    private final Tween hoverX = new Tween(-1F);
    private final Tween hoverW = new Tween(0F);
    private final Tween hoverAlpha = new Tween(0F);
    private int hoveredIndex = -1;
    private boolean stretch = true;

    public GhSegmented(Supplier<T> getter, Consumer<T> setter) {
        this.getter = getter;
        this.setter = setter;
    }

    public GhSegmented<T> option(T value, Supplier<String> label, Integer dot) {
        options.add(new Option<>(value, label, dot));
        return this;
    }

    /** When false, segments size to their labels instead of sharing the width equally. */
    public GhSegmented<T> stretch(boolean value) {
        stretch = value;
        return this;
    }

    /** Width needed to show every label without truncation. */
    public int preferredWidth() {
        int total = 4;
        for (Option<T> option : options) {
            total += segmentNaturalWidth(option);
        }
        return total;
    }

    private int segmentNaturalWidth(Option<T> option) {
        return Math.max(28, Fonts.width(option.label().get(), Fonts.Kind.BODY) + 14 + (option.dot() != null ? 8 : 0));
    }

    private int[] segmentBounds(int index) {
        int inner = w - 4;
        if (options.isEmpty()) {
            return new int[] {x + 2, inner};
        }
        if (!stretch) {
            int sx = x + 2;
            for (int i = 0; i < index; i++) {
                sx += segmentNaturalWidth(options.get(i));
            }
            return new int[] {sx, segmentNaturalWidth(options.get(index))};
        }
        int count = options.size();
        int each = inner / count;
        int total = 0;
        int widest = 0;
        for (Option<T> option : options) {
            int natural = segmentNaturalWidth(option);
            total += natural;
            widest = Math.max(widest, natural);
        }
        if (widest <= each) {
            int sx = x + 2 + each * index;
            return new int[] {sx, index == count - 1 ? inner - each * index : each};
        }
        if (total > inner) {
            // Too narrow for every label: each segment gives up width in proportion instead of the longest losing most.
            int before = 0;
            for (int i = 0; i < index; i++) {
                before += segmentNaturalWidth(options.get(i));
            }
            int sx = x + 2 + before * inner / total;
            int end = index == count - 1 ? x + 2 + inner : x + 2 + (before + segmentNaturalWidth(options.get(index))) * inner / total;
            return new int[] {sx, end - sx};
        }
        // Equal shares would clip the longest label although everything fits: share only the spare width equally.
        int spare = (inner - total) / count;
        int sx = x + 2;
        for (int i = 0; i < index; i++) {
            sx += segmentNaturalWidth(options.get(i)) + spare;
        }
        return new int[] {sx, index == count - 1 ? x + 2 + inner - sx : segmentNaturalWidth(options.get(index)) + spare};
    }

    private int selectedIndex() {
        T current = getter.get();
        for (int i = 0; i < options.size(); i++) {
            if (Objects.equals(options.get(i).value(), current)) {
                return i;
            }
        }
        return -1;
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
        for (int i = 0; i < options.size(); i++) {
            int[] b = segmentBounds(i);
            if (mouse.x() >= b[0] && mouse.x() < b[0] + b[1]) {
                setter.accept(options.get(i).value());
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (options.isEmpty()) {
            return false;
        }
        int index = Math.max(0, selectedIndex());
        if (input.isLeft()) {
            setter.accept(options.get(Math.floorMod(index - 1, options.size())).value());
            return true;
        }
        if (input.isRight()) {
            setter.accept(options.get(Math.floorMod(index + 1, options.size())).value());
            return true;
        }
        return false;
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        trackHover(r);
        GlassRenderer.panel(r.ctx(), x, y, w, h, 6, r.c(t.fieldBg));
        GlassRenderer.ring(r.ctx(), x, y, w, h, 6, r.c(t.strokeDefault));

        int selected = selectedIndex();
        if (selected >= 0) {
            int[] b = segmentBounds(selected);
            if (indicatorX.target() < 0F) {
                indicatorX.snap(b[0]);
                indicatorW.snap(b[1]);
            }
            float ix = indicatorX.animateTo(b[0], 220F, Easing.OUT_EXPO).value();
            float iw = indicatorW.animateTo(b[1], 220F, Easing.OUT_EXPO).value();
            Option<T> sel = options.get(selected);
            // The chosen segment is a raised neutral pill that glides between options; colour dots keep their tint.
            int fill = sel.dot() != null ? Colors.pct(sel.dot(), 22) : t.light ? 0xFFFFFFFF : t.tint(11);
            int stroke = sel.dot() != null ? Colors.pct(sel.dot(), 70) : t.strokeHover;
            if (t.gradient && sel.dot() == null) {
                Gradients.panel(r.ctx(), Math.round(ix), y + 2, Math.round(iw), h - 4, 4, t.accentGradient().withAlphaOf(r.c(Colors.pct(0, 26))));
                Gradients.ring(r.ctx(), Math.round(ix), y + 2, Math.round(iw), h - 4, 4, t.accentGradient().withAlphaOf(r.c(stroke)));
            } else {
                GlassRenderer.panel(r.ctx(), Math.round(ix), y + 2, Math.round(iw), h - 4, 4, r.c(fill));
                GlassRenderer.ring(r.ctx(), Math.round(ix), y + 2, Math.round(iw), h - 4, 4, r.c(stroke));
            }
        }

        hoveredIndex = -1;
        for (int i = 0; i < options.size(); i++) {
            int[] b = segmentBounds(i);
            if (enabled && r.mouseX() >= b[0] && r.mouseX() < b[0] + b[1] && r.mouseY() >= y && r.mouseY() < y + h) {
                hoveredIndex = i;
            }
        }
        if (hoveredIndex >= 0 && hoveredIndex != selected) {
            int[] b = segmentBounds(hoveredIndex);
            if (hoverAlpha.value() <= 0.01F) {
                hoverX.snap(b[0]);
                hoverW.snap(b[1]);
            }
            hoverX.animateTo(b[0], 140F, Easing.OUT_CUBIC);
            hoverW.animateTo(b[1], 140F, Easing.OUT_CUBIC);
        }
        float hoverShown = hoverAlpha.toggle(hoveredIndex >= 0 && hoveredIndex != selected, 110F, 160F, Easing.OUT_QUAD);
        if (hoverShown > 0.01F) {
            GlassRenderer.panel(r.ctx(), Math.round(hoverX.value()), y + 2, Math.round(hoverW.value()), h - 4, 4,
                    r.c(t.tint(5 * hoverShown)));
        }
        for (int i = 0; i < options.size(); i++) {
            Option<T> option = options.get(i);
            int[] b = segmentBounds(i);
            boolean hovered = i == hoveredIndex;
            if (hovered) {
                r.screen().requestPointer();
            }
            int color = !enabled ? t.textDisabled : i == selected ? t.textPrimary : hovered ? t.textPrimary : t.textSecondary;
            String label = option.label().get();
            int dotW = option.dot() != null ? 8 : 0;
            String shown = Fonts.ellipsize(label, Fonts.Kind.BODY, b[1] - 8 - dotW);
            if (hovered && !shown.equals(label)) {
                r.screen().requestTooltip(this, label);
            }
            int contentW = dotW + Fonts.width(shown, Fonts.Kind.BODY);
            int cx = b[0] + (b[1] - contentW) / 2;
            if (option.dot() != null) {
                r.ctx().fill(cx, y + h / 2 - 2, cx + 4, y + h / 2 + 2, r.c(enabled ? option.dot() : Colors.mulAlpha(option.dot(), 0.35F)));
                cx += dotW;
            }
            Fonts.drawCentered(r.ctx(), shown, Fonts.Kind.BODY, cx, y, h, r.c(color));
        }
        GlassRenderer.focusRing(r.ctx(), x, y, w, h, 6, t, focusAnim.value() * r.alpha());
    }
}

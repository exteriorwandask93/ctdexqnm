package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tween;
import net.minecraft.client.input.KeyInput;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Inline dropdown: the options unfold inside the card, right under the field, and push the rows below them down while
 * the height animates; nothing floats over other controls. Single choice closes after a pick; the multi-choice form
 * ({@link #multi}) keeps the list open and shows checkboxes with a summary in the field.
 */
public final class GhAccordion<T> extends GhComponent implements GhSized {
    public static final int HEAD_H = 18;
    private static final int ITEM_H = 16;
    private static final int PAD = 3;
    private final Supplier<List<T>> items;
    private final Function<T, String> label;
    private final Consumer<T> onPick;
    private Supplier<T> selected = () -> null;
    private Predicate<T> checked;
    private Supplier<String> summary;
    private Function<T, Integer> dot = item -> null;
    private final Tween open = new Tween(0F);
    private boolean expanded;
    private int highlighted = -1;

    public GhAccordion(Supplier<List<T>> items, Supplier<T> selected, Consumer<T> onPick, Function<T, String> label) {
        this.items = items;
        this.selected = selected;
        this.onPick = onPick;
        this.label = label;
    }

    /** Multi-choice list: {@code checked} marks the active options, {@code summary} is the text shown in the field. */
    public static <T> GhAccordion<T> multi(Supplier<List<T>> items, Predicate<T> checked, Consumer<T> onToggle,
                                           Function<T, String> label, Supplier<String> summary) {
        GhAccordion<T> accordion = new GhAccordion<>(items, () -> null, onToggle, label);
        accordion.checked = checked;
        accordion.summary = summary;
        return accordion;
    }

    /** Colour dot in front of an option, or null for none. */
    public GhAccordion<T> dot(Function<T, Integer> value) {
        dot = value;
        return this;
    }

    private int listHeight() {
        return items.get().size() * ITEM_H + PAD * 2;
    }

    @Override
    public int heightFor(int width) {
        open.animateTo(expanded ? 1F : 0F, expanded ? 220F : 160F, expanded ? Easing.OUT_QUINT : Easing.OUT_CUBIC);
        return HEAD_H + Math.round((listHeight() + 2) * open.value());
    }

    @Override
    public boolean isFocusable() {
        return true;
    }

    @Override
    public void onFocusChanged(boolean focused) {
        if (!focused && checked == null) {
            expanded = false;
        }
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        if (!mouse.left() || !enabled) {
            return false;
        }
        requestFocus();
        if (mouse.y() < y + HEAD_H) {
            expanded = !expanded;
            return true;
        }
        int index = indexAt(mouse.y());
        List<T> list = items.get();
        if (expanded && index >= 0 && index < list.size()) {
            onPick.accept(list.get(index));
            if (checked == null) {
                expanded = false;
            }
        }
        return true;
    }

    private int indexAt(double my) {
        int top = y + HEAD_H + 2 + PAD;
        return my < top ? -1 : (int) ((my - top) / ITEM_H);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        List<T> list = items.get();
        if (input.isEnterOrSpace()) {
            if (expanded && highlighted >= 0 && highlighted < list.size()) {
                onPick.accept(list.get(highlighted));
                if (checked == null) {
                    expanded = false;
                }
            } else {
                expanded = !expanded;
            }
            return true;
        }
        if (input.isEscape() && expanded) {
            expanded = false;
            return true;
        }
        if ((input.isDown() || input.isUp()) && !list.isEmpty()) {
            if (!expanded && checked == null) {
                int current = list.indexOf(selected.get());
                onPick.accept(list.get(Math.floorMod(current + (input.isDown() ? 1 : -1), list.size())));
            } else {
                highlighted = Math.floorMod((highlighted < 0 ? (input.isDown() ? -1 : 0) : highlighted) + (input.isDown() ? 1 : -1), list.size());
            }
            return true;
        }
        return false;
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        float hover = trackHover(r);
        List<T> list = items.get();
        boolean overHead = enabled && r.over(x, y, w, HEAD_H);
        if (overHead) {
            r.screen().requestPointer();
        }
        float reveal = open.value();
        int fill = Colors.mix(t.fieldBg, t.cardHover, overHead ? hover : 0F);
        GlassRenderer.panel(r.ctx(), x, y, w, HEAD_H, 5, r.c(fill));
        GlassRenderer.ring(r.ctx(), x, y, w, HEAD_H, 5, r.c(Colors.mix(t.strokeDefault, t.strokeHover, Math.max(overHead ? hover : 0F, reveal))));
        T current = selected.get();
        String text = summary != null ? summary.get() : current == null ? "" : label.apply(current);
        int tx = x + 7;
        Integer swatch = current == null ? null : dot.apply(current);
        if (swatch != null) {
            GlassRenderer.panel(r.ctx(), tx, y + (HEAD_H - 6) / 2, 6, 6, 3, r.c(swatch));
            tx += 10;
        }
        int ink = enabled ? t.textPrimary : t.textDisabled;
        Fonts.drawCentered(r.ctx(), Fonts.ellipsize(text, Fonts.Kind.BODY, x + w - 18 - tx), Fonts.Kind.BODY, tx, y, HEAD_H, r.c(ink));
        var matrices = r.ctx().getMatrices();
        matrices.pushMatrix();
        matrices.translate(x + w - 11F, y + HEAD_H / 2F);
        matrices.rotate((float) Math.PI * reveal);
        Icons.CHEVRON_DOWN.draw(r.ctx(), -4, -4, 8, r.c(Colors.mix(t.textTertiary, t.textPrimary, Math.max(hover, reveal))));
        matrices.popMatrix();

        int visible = h - HEAD_H - 2;
        if (reveal > 0.01F && visible > 2) {
            int ly = y + HEAD_H + 2;
            r.ctx().enableScissor(x, ly, x + w, ly + visible);
            GhRender lr = r.withAlpha(Math.min(1F, reveal * 1.4F));
            int full = listHeight();
            GlassRenderer.panel(r.ctx(), x, ly, w, full, 5, lr.c(t.fieldBg));
            GlassRenderer.ring(r.ctx(), x, ly, w, full, 5, lr.c(t.strokeDefault));
            int hoverIndex = expanded && r.over(x, ly, w, visible) ? indexAt(r.mouseY()) : -1;
            if (hoverIndex >= 0 && hoverIndex < list.size()) {
                highlighted = hoverIndex;
                r.screen().requestPointer();
            }
            for (int i = 0; i < list.size(); i++) {
                T item = list.get(i);
                int iy = ly + PAD + i * ITEM_H;
                boolean active = checked != null ? checked.test(item) : item.equals(current);
                if (i == highlighted && expanded) {
                    GlassRenderer.panel(r.ctx(), x + 3, iy, w - 6, ITEM_H, 4, lr.c(t.ghostHover));
                }
                int ix = x + 8;
                if (checked != null) {
                    GlassRenderer.panel(r.ctx(), ix, iy + (ITEM_H - 9) / 2, 9, 9, 3, lr.c(active ? t.accent : t.tint(10)));
                    if (active) {
                        Icons.CHECK.draw(r.ctx(), ix, iy + (ITEM_H - 9) / 2, 9, lr.c(t.onAccent));
                    } else {
                        GlassRenderer.ring(r.ctx(), ix, iy + (ITEM_H - 9) / 2, 9, 9, 3, lr.c(t.strokeHover));
                    }
                    ix += 14;
                }
                Integer itemDot = dot.apply(item);
                if (itemDot != null) {
                    GlassRenderer.panel(r.ctx(), ix, iy + (ITEM_H - 6) / 2, 6, 6, 3, lr.c(itemDot));
                    ix += 10;
                }
                int room = x + w - (checked == null ? 20 : 8) - ix;
                Fonts.drawCentered(r.ctx(), Fonts.ellipsize(label.apply(item), Fonts.Kind.BODY, room), Fonts.Kind.BODY, ix, iy, ITEM_H,
                        lr.c(active ? t.textPrimary : t.textSecondary));
                if (active && checked == null) {
                    Icons.CHECK.draw(r.ctx(), x + w - 16, iy + (ITEM_H - 8) / 2, 8, lr.c(t.accentText));
                }
            }
            r.ctx().disableScissor();
        }
        GlassRenderer.focusRing(r.ctx(), x, y, w, HEAD_H, 5, t, focusAnim.value() * r.alpha());
    }
}

package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tween;
import net.minecraft.client.input.KeyInput;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Square icon button with an on/off state: command-bar toggles (favourites, compact cards) and the star in a module
 * header. {@code framed} draws the bordered well the command bar uses; unframed it is just the icon.
 */
public class GhIconToggle extends GhComponent {
    private final Supplier<Icons> icon;
    private final BooleanSupplier active;
    private final Runnable onClick;
    private final Supplier<String> hint;
    private final Tween activeAnim = new Tween(0F);
    private boolean framed = true;
    private int iconSize = 12;

    public GhIconToggle(Supplier<Icons> icon, BooleanSupplier active, Supplier<String> hint, Runnable onClick) {
        this.icon = icon;
        this.active = active;
        this.hint = hint;
        this.onClick = onClick;
    }

    public GhIconToggle bare(int size) {
        framed = false;
        iconSize = size;
        return this;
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
        onClick.run();
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.isEnterOrSpace() && enabled) {
            onClick.run();
            return true;
        }
        return false;
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        tooltip = hint == null ? null : hint.get();
        float hover = trackHover(r);
        if (isHovered(r)) {
            r.screen().requestPointer();
        }
        boolean on = active.getAsBoolean();
        float lit = activeAnim.toggle(on, 140F, 160F, Easing.OUT_QUAD);
        if (framed) {
            int fill = Colors.mix(t.fieldBg, t.cardHover, hover);
            GlassRenderer.panel(r.ctx(), x, y, w, h, 6, r.c(Colors.mix(fill, t.accentSoft, lit * 0.6F)));
            GlassRenderer.ring(r.ctx(), x, y, w, h, 6, r.c(Colors.mix(t.strokeDefault, t.strokeHover, Math.max(hover, lit))));
        } else if (hover > 0.01F) {
            GlassRenderer.panel(r.ctx(), x, y, w, h, 4, r.c(Colors.mulAlpha(t.ghostHover, hover)));
        }
        int color = Colors.mix(Colors.mix(t.textSecondary, t.textPrimary, hover), t.accentText, lit);
        icon.get().draw(r.ctx(), x + (w - iconSize) / 2, y + (h - iconSize) / 2, iconSize, r.c(enabled ? color : t.textDisabled));
        GlassRenderer.focusRing(r.ctx(), x, y, w, h, framed ? 6 : 4, t, focusAnim.value() * r.alpha());
    }
}

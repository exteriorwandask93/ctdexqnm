package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Key chip in a module header: shows the bound key (or "None"). A click arms it; the next key is bound, Backspace or
 * Delete clears the bind and Escape cancels. Right-click clears directly.
 */
public final class GhBindChip extends GhComponent {
    public static final int HEIGHT = 12;
    private final Supplier<String> keyName;
    private final IntConsumer onBind;
    private boolean listening;

    /** @param keyName current key label, empty when unbound; @param onBind receives the GLFW key code, 0 to clear */
    public GhBindChip(Supplier<String> keyName, IntConsumer onBind) {
        this.keyName = keyName;
        this.onBind = onBind;
    }

    private String text() {
        if (listening) {
            return Tr.t("fc.ui.module.bind_listening");
        }
        String name = keyName.get();
        return name == null || name.isEmpty() ? Tr.t("fc.ui.module.bind_none") : name;
    }

    public int preferredWidth() {
        return Math.min(64, 8 + 8 + 3 + Fonts.width(text(), Fonts.Kind.BADGE) + 5);
    }

    @Override
    public boolean isFocusable() {
        return true;
    }

    @Override
    public boolean consumesText() {
        return listening;
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        if (enabled && mouse.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            listening = false;
            onBind.accept(0);
            return true;
        }
        if (!mouse.left() || !enabled) {
            return false;
        }
        listening = !listening;
        if (listening) {
            requestFocus();
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (!listening) {
            if (input.isEnterOrSpace()) {
                listening = true;
                return true;
            }
            return false;
        }
        listening = false;
        int key = input.key();
        if (input.isEscape()) {
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
            onBind.accept(0);
        } else if (key > 0) {
            onBind.accept(key);
        }
        return true;
    }

    @Override
    public void onFocusChanged(boolean focused) {
        if (!focused) {
            listening = false;
        }
    }

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        tooltip = Tr.t(listening ? "fc.ui.module.bind_hint_listening" : "fc.ui.module.bind_hint");
        float hover = trackHover(r);
        if (isHovered(r)) {
            r.screen().requestPointer();
        }
        String text = Fonts.ellipsize(text(), Fonts.Kind.BADGE, w - 8 - 8 - 3 - 4);
        boolean bound = !listening && keyName.get() != null && !keyName.get().isEmpty();
        float pulse = listening && !AnimClock.reduceMotion() ? 0.6F + 0.4F * (float) Math.sin(AnimClock.animTime() / 180.0) : 1F;
        int fill = listening ? Colors.mulAlpha(t.accentSoft, pulse) : Colors.mix(t.fieldBg, t.cardHover, hover);
        GlassRenderer.panel(r.ctx(), x, y, w, h, 5, r.c(fill));
        GlassRenderer.ring(r.ctx(), x, y, w, h, 5, r.c(listening ? t.accentStroke : Colors.mix(t.strokeDefault, t.strokeHover, hover)));
        int ink = listening ? t.accentText : bound ? t.textPrimary : Colors.mix(t.textTertiary, t.textSecondary, hover);
        Icons.KEYBOARD.draw(r.ctx(), x + 4, y + (h - 8) / 2, 8, r.c(ink));
        Fonts.drawCentered(r.ctx(), text, Fonts.Kind.BADGE, x + 4 + 8 + 3, y, h, r.c(ink));
        GlassRenderer.focusRing(r.ctx(), x, y, w, h, 5, t, focusAnim.value() * r.alpha());
    }
}

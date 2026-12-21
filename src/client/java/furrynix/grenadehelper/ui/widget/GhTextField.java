package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.AnimClock;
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
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Custom single-line text input (§3.4): caret blink 530/530 ms, selection, horizontal scroll, clipboard, 32-step undo
 * with 500 ms typing coalescing, word navigation, multi-click selection, validation states and an optional counter.
 */
public class GhTextField extends GhComponent {
    public enum State { IDLE, ERROR, SUCCESS, VALIDATING }

    private static final long BLINK_MS = 530L;
    private static final long SOLID_AFTER_EDIT_MS = 500L;
    private static final long COALESCE_MS = 500L;
    private static final int UNDO_DEPTH = 32;
    private static final long TRIPLE_CLICK_MS = 400L;
    private static final int PAD = 6;

    private String text = "";
    private int cursor;
    private int anchor;
    private float scroll;
    private int maxLength = 64;
    private Supplier<String> placeholder = () -> "";
    private UnaryOperator<String> filter = s -> s;
    private Consumer<String> onChange;
    private Consumer<String> onSubmit;
    private Runnable onEscape;
    private Runnable onBlur;
    private Icons leadingIcon;
    private boolean clearButton = true;
    private boolean editable = true;
    private String revertValue;
    private State state = State.IDLE;
    private long stateSince;
    private String helper;
    private int helperColor;
    private long lastEdit;
    private long lastTyping = -1L;
    private final Deque<Snapshot> undo = new ArrayDeque<>();
    private final Deque<Snapshot> redo = new ArrayDeque<>();
    private long lastClickAt;
    private int clickCount;
    private boolean dragging;
    private long lastAutoScroll;
    private final Tween shake = new Tween(0F);

    private record Snapshot(String text, int cursor, int anchor) {
    }

    public GhTextField placeholder(Supplier<String> value) {
        placeholder = value;
        return this;
    }

    public GhTextField maxLength(int value) {
        maxLength = value;
        return this;
    }

    /** Transforms inserted text (e.g. uppercase + allowed characters for share codes). */
    public GhTextField filter(UnaryOperator<String> value) {
        filter = value;
        return this;
    }

    public GhTextField onChange(Consumer<String> value) {
        onChange = value;
        return this;
    }

    public GhTextField onSubmit(Consumer<String> value) {
        onSubmit = value;
        return this;
    }

    public GhTextField onEscape(Runnable value) {
        onEscape = value;
        return this;
    }

    public GhTextField onBlur(Runnable value) {
        onBlur = value;
        return this;
    }

    public GhTextField leadingIcon(Icons value) {
        leadingIcon = value;
        return this;
    }

    public GhTextField clearButton(boolean value) {
        clearButton = value;
        return this;
    }

    /** Rename fields revert to this value on Esc. */
    public GhTextField revertTo(String value) {
        revertValue = value;
        return this;
    }

    public void setEditable(boolean value) {
        editable = value;
    }

    public String text() {
        return text;
    }

    /** Replaces the text without firing onChange and resets undo history. */
    public void setText(String value) {
        text = sanitize(value == null ? "" : value);
        if (text.length() > maxLength) {
            text = text.substring(0, maxLength);
        }
        cursor = text.length();
        anchor = cursor;
        undo.clear();
        redo.clear();
        scroll = 0F;
    }

    public void setState(State value, String helperText) {
        if (value != state) {
            stateSince = AnimClock.now();
        }
        state = value;
        helper = helperText;
        if (value == State.ERROR) {
            shake.restart(1F, 0F, 180F, Easing.LINEAR);
        }
    }

    public void setHelper(String helperText, int color) {
        helper = helperText;
        helperColor = color;
    }

    public State state() {
        return state;
    }

    @Override
    public boolean isFocusable() {
        return true;
    }

    @Override
    public boolean consumesText() {
        return true;
    }

    @Override
    public void onFocusChanged(boolean focused) {
        if (focused) {
            lastEdit = AnimClock.now();
        } else {
            dragging = false;
            anchor = cursor;
            if (onBlur != null) {
                onBlur.run();
            }
        }
    }

    // ---- geometry ----------------------------------------------------------------------------------

    private int textLeft() {
        return x + PAD + (leadingIcon != null ? 12 : 0);
    }

    private int textRight() {
        int right = x + w - PAD;
        if (showClear() || state == State.VALIDATING) {
            right -= 12;
        }
        if (showCounter()) {
            right -= Fonts.width(counterText(), Fonts.Kind.CAPTION) + 4;
        }
        return right;
    }

    private boolean showClear() {
        return clearButton && isFocused() && !text.isEmpty() && editable && state != State.VALIDATING;
    }

    private boolean showCounter() {
        return isFocused() && text.length() >= Math.round(maxLength * 0.75F);
    }

    private String counterText() {
        return text.length() + "/" + maxLength;
    }

    private int widthTo(int index) {
        return Fonts.width(text.substring(0, Math.max(0, Math.min(index, text.length()))), Fonts.Kind.BODY);
    }

    private int indexAt(double mx) {
        double local = mx - textLeft() + scroll;
        if (local <= 0) {
            return 0;
        }
        int best = text.length();
        for (int i = 0; i <= text.length(); i++) {
            int wi = widthTo(i);
            if (wi >= local) {
                int prev = i == 0 ? 0 : widthTo(i - 1);
                best = local - prev < wi - local ? Math.max(0, i - 1) : i;
                break;
            }
        }
        return best;
    }

    private void ensureCaretVisible() {
        int visible = Math.max(1, textRight() - textLeft());
        int caretX = widthTo(cursor);
        if (caretX - scroll > visible - 6) {
            scroll = caretX - visible + 6;
        }
        if (caretX - scroll < 0) {
            scroll = Math.max(0, caretX - 6);
        }
        int total = Fonts.width(text, Fonts.Kind.BODY);
        if (total - scroll < visible) {
            scroll = Math.max(0, total - visible + 1);
        }
    }

    // ---- editing -----------------------------------------------------------------------------------

    private static String sanitize(String value) {
        StringBuilder out = new StringBuilder(value.length());
        value.codePoints().forEach(cp -> {
            if (cp == '\n' || cp == '\r' || cp == '\t') {
                out.append(' ');
            } else if (cp != 0xA7 && !Character.isISOControl(cp)) {
                out.appendCodePoint(cp);
            }
        });
        return out.toString();
    }

    private boolean hasSelection() {
        return anchor != cursor;
    }

    private int selStart() {
        return Math.min(anchor, cursor);
    }

    private int selEnd() {
        return Math.max(anchor, cursor);
    }

    public String selectedText() {
        return text.substring(selStart(), selEnd());
    }

    private void pushUndo(boolean typing) {
        long now = AnimClock.now();
        if (typing && lastTyping >= 0 && now - lastTyping < COALESCE_MS && !undo.isEmpty()) {
            lastTyping = now;
            return;
        }
        lastTyping = typing ? now : -1L;
        undo.push(new Snapshot(text, cursor, anchor));
        while (undo.size() > UNDO_DEPTH) {
            undo.removeLast();
        }
        redo.clear();
    }

    private void apply(String newText, int newCursor) {
        boolean changed = !newText.equals(text);
        text = newText;
        cursor = Math.max(0, Math.min(newCursor, text.length()));
        anchor = cursor;
        lastEdit = AnimClock.now();
        ensureCaretVisible();
        if (changed && onChange != null) {
            onChange.accept(text);
        }
    }

    public void insert(String raw, boolean typing) {
        if (!editable) {
            return;
        }
        String clean = filter.apply(sanitize(raw));
        String before = text.substring(0, selStart());
        String after = text.substring(selEnd());
        int room = maxLength - before.length() - after.length();
        if (room <= 0 && clean.length() > 0) {
            return;
        }
        if (clean.length() > room) {
            clean = clean.substring(0, room);
        }
        if (clean.isEmpty() && !hasSelection()) {
            return;
        }
        pushUndo(typing);
        apply(before + clean + after, before.length() + clean.length());
    }

    private void deleteRange(int start, int end) {
        if (!editable || start == end) {
            return;
        }
        pushUndo(false);
        apply(text.substring(0, start) + text.substring(end), start);
    }

    private int wordLeft(int from) {
        int i = from;
        while (i > 0 && Character.isWhitespace(text.charAt(i - 1))) {
            i--;
        }
        while (i > 0 && !Character.isWhitespace(text.charAt(i - 1))) {
            i--;
        }
        return i;
    }

    private int wordRight(int from) {
        int i = from;
        while (i < text.length() && Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        while (i < text.length() && !Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private void moveTo(int index, boolean extend) {
        cursor = Math.max(0, Math.min(index, text.length()));
        if (!extend) {
            anchor = cursor;
        }
        lastEdit = AnimClock.now();
        ensureCaretVisible();
    }

    public void selectAll() {
        anchor = 0;
        cursor = text.length();
        ensureCaretVisible();
    }

    private void undoStep() {
        if (undo.isEmpty()) {
            return;
        }
        redo.push(new Snapshot(text, cursor, anchor));
        Snapshot s = undo.pop();
        lastTyping = -1L;
        restore(s);
    }

    private void redoStep() {
        if (redo.isEmpty()) {
            return;
        }
        undo.push(new Snapshot(text, cursor, anchor));
        Snapshot s = redo.pop();
        lastTyping = -1L;
        restore(s);
    }

    private void restore(Snapshot s) {
        boolean changed = !s.text().equals(text);
        text = s.text();
        cursor = s.cursor();
        anchor = s.anchor();
        lastEdit = AnimClock.now();
        ensureCaretVisible();
        if (changed && onChange != null) {
            onChange.accept(text);
        }
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        boolean ctrl = input.hasCtrlOrCmd();
        boolean shift = input.hasShift();
        int key = input.key();
        if (input.isEscape()) {
            if (revertValue != null && !revertValue.equals(text)) {
                setText(revertValue);
                if (onChange != null) {
                    onChange.accept(text);
                }
            }
            if (onEscape != null) {
                onEscape.run();
            }
            screen().focusComponent(null);
            return true;
        }
        if (input.isEnter() || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (onSubmit != null && state != State.VALIDATING) {
                onSubmit.accept(text);
            }
            return true;
        }
        if (input.isSelectAll()) {
            selectAll();
            return true;
        }
        if (input.isCopy()) {
            if (hasSelection()) {
                mc().keyboard.setClipboard(selectedText());
            }
            return true;
        }
        if (input.isCut()) {
            if (hasSelection()) {
                mc().keyboard.setClipboard(selectedText());
                deleteRange(selStart(), selEnd());
            }
            return true;
        }
        if (input.isPaste()) {
            insert(mc().keyboard.getClipboard(), false);
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_Z) {
            if (shift) {
                redoStep();
            } else {
                undoStep();
            }
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_Y) {
            redoStep();
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (hasSelection()) {
                    deleteRange(selStart(), selEnd());
                } else if (cursor > 0) {
                    deleteRange(ctrl ? wordLeft(cursor) : cursor - 1, cursor);
                }
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (hasSelection()) {
                    deleteRange(selStart(), selEnd());
                } else if (cursor < text.length()) {
                    deleteRange(cursor, ctrl ? wordRight(cursor) : cursor + 1);
                }
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                if (!shift && hasSelection() && !ctrl) {
                    moveTo(selStart(), false);
                } else {
                    moveTo(ctrl ? wordLeft(cursor) : cursor - 1, shift);
                }
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (!shift && hasSelection() && !ctrl) {
                    moveTo(selEnd(), false);
                } else {
                    moveTo(ctrl ? wordRight(cursor) : cursor + 1, shift);
                }
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                moveTo(0, shift);
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                moveTo(text.length(), shift);
                return true;
            }
            default -> {
                // Swallow plain printable keys so screen shortcuts (G, H, /) never fire while typing.
                return !ctrl && !input.hasAlt() && key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_GRAVE_ACCENT;
            }
        }
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (!input.isValidChar()) {
            return false;
        }
        insert(input.asString(), true);
        return true;
    }

    @Override
    public boolean mouseClicked(GhMouse mouse) {
        if (!mouse.left()) {
            return false;
        }
        if (showClear() && mouse.x() >= x + w - PAD - 10) {
            pushUndo(false);
            apply("", 0);
            requestFocus();
            return true;
        }
        boolean wasFocused = isFocused();
        requestFocus();
        long now = AnimClock.now();
        clickCount = now - lastClickAt < TRIPLE_CLICK_MS ? clickCount + 1 : 1;
        lastClickAt = now;
        int index = indexAt(mouse.x());
        if (clickCount >= 3) {
            selectAll();
        } else if (clickCount == 2 || mouse.doubled()) {
            int start = index;
            int end = index;
            while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
                start--;
            }
            while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
                end++;
            }
            anchor = start;
            cursor = end;
        } else {
            moveTo(index, mouse.shift() && wasFocused);
            dragging = true;
            screen().captureMouse(this);
        }
        lastEdit = now;
        return true;
    }

    @Override
    public boolean mouseDragged(GhMouse mouse, double dx, double dy) {
        if (!dragging) {
            return false;
        }
        long now = AnimClock.now();
        if (mouse.x() < textLeft() || mouse.x() > textRight()) {
            if (now - lastAutoScroll >= 30L) {
                lastAutoScroll = now;
                cursor = Math.max(0, Math.min(text.length(), cursor + (mouse.x() < textLeft() ? -1 : 1)));
                ensureCaretVisible();
            }
        } else {
            cursor = indexAt(mouse.x());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(GhMouse mouse) {
        dragging = false;
        return true;
    }

    // ---- rendering ---------------------------------------------------------------------------------

    @Override
    public void render(GhRender r) {
        ThemeTokens t = r.theme();
        DrawContext ctx = r.ctx();
        float hover = trackHover(r);
        if (contains(r.mouseX(), r.mouseY())) {
            r.screen().requestCursor(editable ? StandardCursors.IBEAM : StandardCursors.NOT_ALLOWED);
        }
        boolean focused = isFocused();
        float s = shake.value();
        int ox = s > 0F ? Math.round(3F * (float) Math.sin(s * Math.PI * 6.0) * s) : 0;
        int bx = x + ox;

        GlassRenderer.panel(ctx, bx, y, w, h, 6, r.c(editable ? t.fieldBg : t.fieldBgDisabled));
        int stroke;
        boolean successActive = state == State.SUCCESS && AnimClock.now() - stateSince < 1200L;
        if (state == State.ERROR) {
            stroke = Colors.pct(t.danger, 90);
        } else if (successActive) {
            stroke = Colors.pct(t.success, 80);
        } else if (focused) {
            stroke = Colors.pct(t.accent, 80);
        } else {
            stroke = Colors.mix(t.strokeDefault, t.strokeHover, hover);
        }
        GlassRenderer.ring(ctx, bx, y, w, h, 6, r.c(stroke));
        if (focused) {
            int outer = state == State.ERROR ? Colors.pct(t.danger, 25) : t.focusOuter;
            GlassRenderer.ring(ctx, bx - 1, y - 1, w + 2, h + 2, 7, r.c(outer));
            GlassRenderer.ring(ctx, bx - 2, y - 2, w + 4, h + 4, 8, r.c(Colors.mulAlpha(outer, 0.6F)));
        }

        if (leadingIcon != null) {
            leadingIcon.draw(ctx, bx + PAD - 1, y + (h - 8) / 2, 8, r.c(focused ? t.textSecondary : t.textTertiary));
        }

        int left = textLeft() + ox;
        int right = textRight() + ox;
        float textY = Fonts.centerY(Fonts.Kind.BODY, y, h);
        ctx.enableScissor(left - 1, y + 1, right + 1, y + h - 1);
        if (text.isEmpty()) {
            Fonts.draw(ctx, placeholder.get(), Fonts.Kind.BODY, left, textY, r.c(t.textTertiary));
        } else {
            int drawX = Math.round(left - scroll);
            if (hasSelection() && focused) {
                int sx = drawX + widthTo(selStart());
                int ex = drawX + widthTo(selEnd());
                ctx.fill(sx, y + 4, ex, y + h - 4, r.c(Colors.pct(t.accent, 35)));
            }
            Fonts.draw(ctx, text, Fonts.Kind.BODY, drawX, textY, r.c(editable ? t.textPrimary : t.textDisabled));
        }
        if (focused && editable && state != State.VALIDATING) {
            long now = AnimClock.now();
            boolean solid = now - lastEdit < SOLID_AFTER_EDIT_MS;
            boolean on = solid || ((now - lastEdit - SOLID_AFTER_EDIT_MS) / BLINK_MS) % 2 == 0;
            if (on) {
                int cx = Math.round(left - scroll) + widthTo(cursor);
                int cy = y + (h - 10) / 2;
                ctx.fill(cx, cy, cx + 1, cy + 10, r.c(t.accent));
            }
        }
        ctx.disableScissor();

        int trailingX = x + w - PAD - 8 + ox;
        if (state == State.VALIDATING) {
            Icons.spinner(ctx, trailingX, y + (h - 8) / 2, 8, r.c(t.accent));
        } else if (showClear()) {
            boolean overClear = r.over(trailingX - 1, y, 12, h);
            if (overClear) {
                r.screen().requestPointer();
            }
            Icons.CLOSE.draw(ctx, trailingX, y + (h - 8) / 2, 8, r.c(overClear ? t.textPrimary : t.textTertiary));
        }
        if (showCounter()) {
            String counter = counterText();
            int cw = Fonts.width(counter, Fonts.Kind.CAPTION);
            int cx = x + w - PAD - cw - (showClear() || state == State.VALIDATING ? 12 : 0) + ox;
            Fonts.drawCentered(ctx, counter, Fonts.Kind.CAPTION, cx, y, h, r.c(text.length() >= maxLength ? t.warning : t.textTertiary));
        }
        if (helper != null && !helper.isEmpty()) {
            int color = state == State.ERROR ? t.danger : successActive ? t.success : helperColor != 0 ? helperColor : t.textTertiary;
            Fonts.draw(ctx, Fonts.ellipsize(helper, Fonts.Kind.CAPTION, w), Fonts.Kind.CAPTION, x, y + h + 2, r.c(color));
        }
    }
}

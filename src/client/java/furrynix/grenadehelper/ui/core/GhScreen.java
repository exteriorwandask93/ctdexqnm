package furrynix.grenadehelper.ui.core;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.Cursor;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Base screen for the Liquid Glass UI: one blur per frame, open/close motion, overlay layer stack
 * (popover, toast, tooltip) separated with {@code createNewRootLayer()}, focus management and key routing.
 */
public abstract class GhScreen extends Screen {
    private static final long TOOLTIP_DELAY_MS = 450L;

    protected final GhContainer root = new GhContainer();
    protected final AnimClock clock = new AnimClock();
    protected Breakpoints.ShellLayout shell;
    private final List<Layer> layers = new ArrayList<>();
    private final Tween openAnim = new Tween(0F);
    protected final furrynix.grenadehelper.ui.widget.GhToastHost toasts = new furrynix.grenadehelper.ui.widget.GhToastHost();
    private GhComponent focused;
    private GhComponent mouseCapture;
    private boolean keyboardFocusVisible;
    private boolean closing;
    private boolean closed;
    private Cursor requestedCursor;
    private Object tooltipOwner;
    private String tooltipText;
    private long tooltipSince;
    private Object tooltipCandidate;
    private String tooltipCandidateText;
    private final Tween tooltipAnim = new Tween(0F);
    private float frameDt;
    private boolean frameBegun;

    protected GhScreen(Text title) {
        super(title);
        root.screen = this;
    }

    public static final class Layer {
        final GhComponent content;
        final Runnable onDismiss;
        final GhComponent previousFocus;
        final Tween anim = new Tween(0F);
        boolean dismissing;

        Layer(GhComponent content, Runnable onDismiss, GhComponent previousFocus) {
            this.content = content;
            this.onDismiss = onDismiss;
            this.previousFocus = previousFocus;
        }
    }

    // ---- lifecycle ----------------------------------------------------------------------------------

    @Override
    protected void init() {
        shell = Breakpoints.compute(width, height, ThemeTokens.current().compact);
        Fonts.clearCache();
        // Bring the animation timeline up to date first, so the open transition starts from this moment.
        AnimClock.frame();
        if (!openAnim.running() && openAnim.target() == 0F && !closing) {
            openAnim.restart(0F, 1F, 220F, Easing.OUT_QUINT);
        }
        layoutScreen();
        for (Layer layer : layers) {
            layer.content.layout();
        }
    }

    /** Opens fully shown: for a screen that replaces itself in place and must not replay the open transition. */
    protected void skipOpenAnimation() {
        openAnim.snap(1F);
    }

    /** Positions {@link #root} and all children for the current {@link #shell}. */
    protected abstract void layoutScreen();

    /** Draws the shell and root content; called inside the open/close transform. */
    protected abstract void renderScreen(GhRender r);

    /** Screen-level shortcuts after focus and layers declined the key. */
    protected boolean handleShortcut(KeyInput input) {
        return false;
    }

    public Breakpoints.ShellLayout shell() {
        return shell;
    }

    public float frameDt() {
        return frameDt;
    }

    @Override
    public void close() {
        if (closing) {
            return;
        }
        closing = true;
        if (focused != null) {
            focused.onFocusChanged(false);
            focused = null;
        }
        openAnim.restart(openAnim.value(), 0F, 140F, Easing.IN_CUBIC);
        if (AnimClock.reduceMotion()) {
            finishClose();
        }
    }

    protected void finishClose() {
        if (closed) {
            return;
        }
        closed = true;
        if (UiRuntime.store() != null) {
            UiRuntime.store().flush();
        }
        super.close();
    }

    @Override
    public void removed() {
        if (UiRuntime.store() != null) {
            UiRuntime.store().flush();
        }
        MenuBlur.restore(client);
        super.removed();
    }

    // ---- rendering ----------------------------------------------------------------------------------

    /** Starts a frame once, whichever of {@link #renderBackground} and {@link #render} runs first. */
    private void beginFrame() {
        if (!frameBegun) {
            frameBegun = true;
            AnimClock.frame();
            frameDt = clock.tick();
        }
    }

    /** Whether the floating particles are drawn behind this screen. */
    protected boolean backgroundParticles() {
        return true;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        beginFrame();
        ThemeTokens theme = ThemeTokens.current();
        float scrimProgress = closing ? openAnim.value() : Math.min(1F, openAnim.value() * 1.22F);
        MenuBlur.apply(client, theme.blur ? theme.blurStrength : 0);
        if (theme.blur) {
            try {
                // Vanilla allows exactly one blur per frame; never call it from layers.
                applyBlur(context);
            } catch (IllegalStateException ignored) {
            }
        }
        int scrim = client != null && client.world == null ? theme.scrimNoWorld : theme.blur ? theme.scrimWorld : Colors.pct(0x05070C, 80);
        context.fill(0, 0, width, height, Colors.mulAlpha(scrim, scrimProgress));
        if (backgroundParticles()) {
            MenuParticles.render(context, theme, width, height, frameDt, Math.min(1F, scrimProgress), mouseX, mouseY);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        beginFrame();
        frameBegun = false;
        ThemeTokens theme = ThemeTokens.current();
        requestedCursor = null;
        tooltipCandidate = null;
        tooltipCandidateText = null;

        float open = openAnim.value();
        float scale = closing ? 0.98F + 0.02F * open : 0.96F + 0.04F * open;
        float offsetY = closing ? 0F : 8F * (1F - open);
        boolean baseBlocked = topBlocks(mouseX, mouseY, -1);

        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(width / 2F, height / 2F + offsetY);
        matrices.scale(scale, scale);
        matrices.translate(-width / 2F, -height / 2F);
        GhRender base = new GhRender(context, mouseX, mouseY, frameDt, theme, this, open);
        renderScreen(baseBlocked || open < 0.999F && closing ? base.withoutMouse() : base);
        matrices.popMatrix();

        for (int i = 0; i < layers.size(); i++) {
            Layer layer = layers.get(i);
            context.createNewRootLayer();
            float progress = layer.anim.value();
            boolean blocked = topBlocks(mouseX, mouseY, i);
            GhRender lr = new GhRender(context, mouseX, mouseY, frameDt, theme, this, progress * open);
            matrices.pushMatrix();
            matrices.translate(0F, -4F * (1F - progress));
            layer.content.render(blocked ? lr.withoutMouse() : lr);
            matrices.popMatrix();
        }
        layers.removeIf(layer -> layer.dismissing && layer.anim.value() <= 0.001F);

        renderToasts(new GhRender(context, mouseX, mouseY, frameDt, theme, this, open));
        renderTooltip(context, theme, mouseX, mouseY, open);

        if (requestedCursor != null) {
            context.setCursor(requestedCursor);
        }
        if (closing && open <= 0.001F) {
            finishClose();
        }
    }

    /** Hook for the toast host (drawn above layers, below tooltips). */
    protected void renderToasts(GhRender r) {
        r.ctx().createNewRootLayer();
        toasts.render(r);
    }

    public furrynix.grenadehelper.ui.widget.GhToastHost toasts() {
        return toasts;
    }

    private void renderTooltip(DrawContext context, ThemeTokens theme, int mouseX, int mouseY, float open) {
        long now = AnimClock.now();
        if (tooltipCandidate == null) {
            tooltipOwner = null;
            tooltipText = null;
            tooltipAnim.snap(0F);
            return;
        }
        if (tooltipCandidate != tooltipOwner || !tooltipCandidateText.equals(tooltipText)) {
            tooltipOwner = tooltipCandidate;
            tooltipText = tooltipCandidateText;
            tooltipSince = now;
            tooltipAnim.snap(0F);
        }
        if (now - tooltipSince < TOOLTIP_DELAY_MS) {
            return;
        }
        float a = tooltipAnim.toggle(true, 100F, 100F, Easing.OUT_QUAD) * open;
        context.createNewRootLayer();
        drawTooltip(context, theme, tooltipText, mouseX + 10, mouseY + 12, a);
    }

    /** Tooltip: glass L3, padding 6, max width 220, clamped to the window. */
    protected void drawTooltip(DrawContext context, ThemeTokens theme, String text, int x, int y, float alpha) {
        furrynix.grenadehelper.ui.widget.GhTooltip.draw(context, theme, text, x, y, width, height, alpha);
    }

    public static List<String> wrap(String text, Fonts.Kind kind, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return lines;
        }
        for (String paragraph : text.split("\n")) {
            StringBuilder current = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (Fonts.width(candidate, kind) > maxWidth && !current.isEmpty()) {
                    lines.add(current.toString());
                    current = new StringBuilder(word);
                } else {
                    current = new StringBuilder(candidate);
                }
            }
            lines.add(Fonts.ellipsize(current.toString(), kind, maxWidth));
        }
        return lines;
    }

    public void requestTooltip(Object owner, String text) {
        tooltipCandidate = owner;
        tooltipCandidateText = text;
    }

    public void requestCursor(Cursor cursor) {
        requestedCursor = cursor;
    }

    public void requestPointer() {
        requestedCursor = StandardCursors.POINTING_HAND;
    }

    // ---- layers ------------------------------------------------------------------------------------

    public void pushPopover(GhComponent content, Runnable onDismiss) {
        content.screen = this;
        content.layout();
        Layer layer = new Layer(content, onDismiss, focused);
        layer.anim.restart(0F, 1F, 160F, Easing.OUT_CUBIC);
        layers.add(layer);
    }

    /** Closes a layer without firing its dismiss callback (used after confirm actions). */
    public void closeLayer(GhComponent content) {
        for (Layer layer : layers) {
            if (layer.content == content && !layer.dismissing) {
                layer.dismissing = true;
                layer.anim.restart(layer.anim.value(), 0F, 120F, Easing.IN_CUBIC);
                if (focused != null && isInside(focused, content)) {
                    focusComponent(layer.previousFocus);
                }
            }
        }
    }

    public void dismissTopLayer() {
        Layer top = topLayer();
        if (top != null) {
            closeLayer(top.content);
            if (top.onDismiss != null) {
                top.onDismiss.run();
            }
        }
    }

    public boolean hasLayer(GhComponent content) {
        return layers.stream().anyMatch(layer -> layer.content == content && !layer.dismissing);
    }

    private Layer topLayer() {
        for (int i = layers.size() - 1; i >= 0; i--) {
            if (!layers.get(i).dismissing) {
                return layers.get(i);
            }
        }
        return null;
    }

    /** True when a layer above {@code index} captures the given point. */
    protected final boolean topBlocks(int mouseX, int mouseY, int index) {
        for (int i = layers.size() - 1; i > index; i--) {
            Layer layer = layers.get(i);
            if (layer.dismissing) {
                continue;
            }
            if (layer.content.contains(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isInside(GhComponent component, GhComponent ancestor) {
        for (GhComponent c = component; c != null; c = c.parent) {
            if (c == ancestor) {
                return true;
            }
        }
        return false;
    }

    // ---- focus -------------------------------------------------------------------------------------

    public GhComponent focused() {
        return focused;
    }

    public boolean keyboardFocusVisible() {
        return keyboardFocusVisible;
    }

    public void focusComponent(GhComponent component) {
        if (focused == component) {
            return;
        }
        GhComponent previous = focused;
        focused = component;
        if (previous != null) {
            previous.onFocusChanged(false);
        }
        if (component != null) {
            component.onFocusChanged(true);
        }
    }

    public void captureMouse(GhComponent component) {
        mouseCapture = component;
    }

    private GhComponent focusScope() {
        Layer top = topLayer();
        return top == null ? root : top.content;
    }

    private void cycleFocus(boolean backwards) {
        List<GhComponent> focusables = new ArrayList<>();
        focusScope().collectFocusables(focusables);
        if (focusables.isEmpty()) {
            return;
        }
        int index = focusables.indexOf(focused);
        int next = index < 0 ? (backwards ? focusables.size() - 1 : 0)
                : Math.floorMod(index + (backwards ? -1 : 1), focusables.size());
        keyboardFocusVisible = true;
        focusComponent(focusables.get(next));
    }

    // ---- input -------------------------------------------------------------------------------------

    protected boolean acceptsInput() {
        return true;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (!acceptsInput()) {
            return false;
        }
        if (closing) {
            return true;
        }
        keyboardFocusVisible = false;
        if (toasts.mouseClicked(click.x(), click.y())) {
            return true;
        }
        GhMouse mouse = new GhMouse(click.x(), click.y(), click.button(), click.modifiers(), doubled);
        GhComponent focusBefore = focused;
        boolean handled = false;
        for (int i = layers.size() - 1; i >= 0 && !handled; i--) {
            Layer layer = layers.get(i);
            if (layer.dismissing) {
                continue;
            }
            if (layer.content.contains(mouse.x(), mouse.y())) {
                layer.content.mouseClicked(mouse);
                handled = true;
            } else {
                dismissTopLayerAt(i);
                handled = true;
            }
        }
        if (!handled) {
            root.mouseClicked(mouse);
        }
        if (focused == focusBefore && focused != null && !focused.contains(mouse.x(), mouse.y()) && mouseCapture != focused) {
            focusComponent(null);
        }
        return true;
    }

    private void dismissTopLayerAt(int index) {
        Layer layer = layers.get(index);
        closeLayer(layer.content);
        if (layer.onDismiss != null) {
            layer.onDismiss.run();
        }
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (!acceptsInput()) {
            return false;
        }
        GhMouse mouse = new GhMouse(click.x(), click.y(), click.button(), click.modifiers(), false);
        GhComponent capture = mouseCapture;
        mouseCapture = null;
        if (capture != null) {
            return capture.mouseReleased(mouse);
        }
        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (!acceptsInput()) {
            return false;
        }
        if (mouseCapture != null) {
            GhMouse mouse = new GhMouse(click.x(), click.y(), click.button(), click.modifiers(), false);
            return mouseCapture.mouseDragged(mouse, deltaX, deltaY);
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!acceptsInput()) {
            return false;
        }
        for (int i = layers.size() - 1; i >= 0; i--) {
            Layer layer = layers.get(i);
            if (layer.dismissing) {
                continue;
            }
            if (layer.content.contains(mouseX, mouseY)) {
                return layer.content.mouseScrolled(mouseX, mouseY, verticalAmount);
            }
        }
        return root.mouseScrolled(mouseX, mouseY, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (!acceptsInput()) {
            return false;
        }
        if (closing) {
            return true;
        }
        if (input.isTab()) {
            cycleFocus(input.hasShift());
            return true;
        }
        if (focused != null && focused.keyPressed(input)) {
            return true;
        }
        Layer top = topLayer();
        if (top != null && top.content.keyPressed(input)) {
            return true;
        }
        if (input.isEscape()) {
            if (top != null) {
                dismissTopLayer();
            } else if (focused != null) {
                focusComponent(null);
            } else {
                close();
            }
            return true;
        }
        return handleShortcut(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (!acceptsInput()) {
            return false;
        }
        if (focused != null && focused.charTyped(input)) {
            return true;
        }
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    /** True when no text input owns the keyboard, so single-letter shortcuts may fire. */
    public boolean typingFocused() {
        return focused != null && focused.consumesText();
    }

    public static boolean isKey(KeyInput input, int key) {
        return input.key() == key;
    }

    public static boolean ctrl(KeyInput input) {
        return input.hasCtrlOrCmd();
    }

    protected static final int KEY_F2 = GLFW.GLFW_KEY_F2;
}

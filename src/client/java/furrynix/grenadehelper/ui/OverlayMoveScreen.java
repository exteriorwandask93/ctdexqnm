package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.display.WindowsDisplay;
import furrynix.grenadehelper.hud.InfoOverlay;
import furrynix.grenadehelper.hud.Keystrokes;
import furrynix.grenadehelper.hud.InfoOverlayLayout;
import furrynix.grenadehelper.hud.MusicOverlay;
import furrynix.grenadehelper.hud.MusicOverlayLayout;
import furrynix.grenadehelper.hud.TikTokLayout;
import furrynix.grenadehelper.hud.TikTokOverlay;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GhScreen;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.widget.GhButton;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.util.List;

/**
 * "Move overlay" mode: the game HUD stays visible under a light scrim while an overlay is dragged with the mouse
 * (or nudged with the arrow keys). The position is clamped to the window and saved as the bar moves.
 */
public final class OverlayMoveScreen extends GhScreen {
    private static final int CARD_W = 280;
    private static final int PAD = 14;
    private static final int BUTTON_H = 20;

    private final Screen parent;
    private final SupabaseAccessController access;
    private final GhButton reset;
    private final GhButton done;
    private Handle selected;
    private int cardX;
    private int cardY;
    private int cardH;
    private List<String> hintLines = List.of();
    private boolean returned;

    public OverlayMoveScreen(Screen parent) {
        this(parent, Target.INFO);
    }

    public enum Target { INFO, MUSIC, KEYSTROKES, TIKTOK }

    public OverlayMoveScreen(Screen parent, Target focus) {
        super(Text.literal("Furrynix Client Overlay"));
        this.parent = parent;
        this.access = FurrynixClient.access();
        reset = root.add(GhButton.of("fc.ui.overlay.reset", GhButton.Variant.SECONDARY, this::resetPosition).icon(Icons.UNDO));
        done = root.add(GhButton.of("fc.ui.overlay.done", GhButton.Variant.PRIMARY, this::close).icon(Icons.CHECK));
        // The requested handle starts on top even if several overlays were saved in the same place.
        UiSettings.Hud hud = UiRuntime.settings().hud;
        if (focus != Target.INFO && hud.overlay.enabled) root.add(new Handle(Target.INFO));
        if (focus != Target.MUSIC && hud.music.enabled) root.add(new Handle(Target.MUSIC));
        if (focus != Target.KEYSTROKES && hud.keystrokes.enabled && hud.keystrokes.hasElements()) {
            root.add(new Handle(Target.KEYSTROKES));
        }
        if (focus != Target.TIKTOK && hud.tiktokEnabled && WindowsDisplay.supported()) root.add(new Handle(Target.TIKTOK));
        selected = root.add(new Handle(focus));
    }

    private static void markDirty() {
        if (UiRuntime.store() != null) {
            UiRuntime.store().markDirty();
        }
    }

    private void resetPosition() {
        if (selected.target == Target.MUSIC) {
            MusicOverlayLayout.reset(UiRuntime.settings().hud.music);
        } else {
            selected.placement().resetPosition();
        }
        markDirty();
    }

    private void moveTo(int x, int y) {
        if (selected.target == Target.MUSIC) {
            MusicOverlayLayout.place(UiRuntime.settings().hud.music, x, y, width, height);
        } else {
            int screenW = width, screenH = height;
            if (selected.target == Target.TIKTOK) {
                var window = client.getWindow();
                screenW = window.getWidth() / window.getScaleFactor();
                screenH = window.getHeight() / window.getScaleFactor();
            }
            if ((selected.target == Target.KEYSTROKES || selected.target == Target.TIKTOK) && selected.dragging) {
                x = Keystrokes.snap(x, screenW - selected.w());
                y = Keystrokes.snap(y, screenH - selected.h());
            }
            InfoOverlayLayout.place(selected.placement(), x, y, screenW, screenH, selected.w(), selected.h());
        }
        markDirty();
    }

    @Override
    protected void layoutScreen() {
        root.setBounds(0, 0, width, height);
        int cardW = Math.min(CARD_W, width - 16);
        hintLines = wrap(Tr.t("fc.ui.overlay.move_hint"), Fonts.Kind.BODY, cardW - PAD * 2);
        cardH = PAD + Fonts.Kind.TITLE.lineHeight + 6 + hintLines.size() * Fonts.Kind.BODY.lineHeight + 12 + BUTTON_H + PAD;
        cardX = (width - cardW) / 2;
        cardY = (height - cardH) / 2;
        int doneW = Math.max(72, done.preferredWidth());
        int resetW = Math.min(reset.preferredWidth(), cardW - PAD * 2 - doneW - 6);
        int by = cardY + cardH - PAD - BUTTON_H;
        done.setBounds(cardX + cardW - PAD - doneW, by, doneW, BUTTON_H);
        reset.setBounds(done.x() - 6 - resetW, by, resetW, BUTTON_H);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // No blur and no menu scrim: the HUD underneath must stay readable while positioning.
    }

    @Override
    protected void renderScreen(GhRender r) {
        ThemeTokens t = r.theme();
        r.ctx().fill(-32, -32, width + 32, height + 32, r.c(Colors.pct(0x05070C, 38)));
        int cardW = Math.min(CARD_W, width - 16);
        // Drawn over the live HUD without blur, so the card needs a near-opaque base to stay readable.
        Surfaces.dialog(r.ctx(), t, cardX, cardY, cardW, cardH, 10, true, r.alpha());
        String title = Fonts.ellipsize(Tr.t(switch (selected.target) {
            case TIKTOK -> "fc.ui.tiktok.move";
            case MUSIC -> "fc.ui.music.move_title";
            case KEYSTROKES -> "fc.ui.keystrokes.move";
            case INFO -> "fc.ui.overlay.move_title";
        }),
                Fonts.Kind.TITLE, cardW - PAD * 2);
        Fonts.drawCentered(r.ctx(), title, Fonts.Kind.TITLE, cardX + PAD, cardY + PAD, Fonts.Kind.TITLE.lineHeight, r.c(t.textPrimary));
        int ly = cardY + PAD + Fonts.Kind.TITLE.lineHeight + 6;
        for (String line : hintLines) {
            Fonts.drawCentered(r.ctx(), line, Fonts.Kind.BODY, cardX + PAD, ly, Fonts.Kind.BODY.lineHeight, r.c(t.textSecondary));
            ly += Fonts.Kind.BODY.lineHeight;
        }
        root.render(r);
    }

    @Override
    protected boolean handleShortcut(KeyInput input) {
        if (input.isEnter()) {
            close();
            return true;
        }
        int step = input.hasShift() ? 10 : 1;
        int dx = input.isLeft() ? -step : input.isRight() ? step : 0;
        int dy = input.isUp() ? -step : input.isDown() ? step : 0;
        if (dx != 0 || dy != 0) {
            moveTo(selected.x() + dx, selected.y() + dy);
            return true;
        }
        return false;
    }

    @Override
    protected void finishClose() {
        if (returned) {
            return;
        }
        returned = true;
        if (client != null) {
            client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** The overlay itself: follows the cursor by its grab point while the left button is held. */
    private final class Handle extends GhComponent {
        private final Target target;
        private double grabX;
        private double grabY;
        private boolean dragging;

        Handle(Target target) {
            this.target = target;
        }

        UiSettings.InfoOverlay placement() {
            var hud = UiRuntime.settings().hud;
            if (target == Target.TIKTOK) return hud.tiktokPosition;
            return target == Target.KEYSTROKES ? hud.keystrokes : hud.overlay;
        }

        @Override
        public boolean mouseClicked(GhMouse mouse) {
            if (!mouse.left()) {
                return false;
            }
            selected = this;
            grabX = mouse.x() - x;
            grabY = mouse.y() - y;
            dragging = true;
            screen().captureMouse(this);
            return true;
        }

        @Override
        public boolean mouseDragged(GhMouse mouse, double dx, double dy) {
            if (dragging) {
                moveTo((int) Math.round(mouse.x() - grabX), (int) Math.round(mouse.y() - grabY));
            }
            return true;
        }

        @Override
        public boolean mouseReleased(GhMouse mouse) {
            dragging = false;
            return true;
        }

        @Override
        public void render(GhRender r) {
            if (target == Target.TIKTOK) {
                var window = client.getWindow();
                int scale = window.getScaleFactor();
                var bounds = TikTokLayout.resolve(UiRuntime.settings().hud, window.getWidth() / scale, window.getHeight() / scale);
                setBounds(bounds.x(), bounds.y(), bounds.width(), bounds.height());
                TikTokOverlay.preview(r, bounds, selected == this);
            } else if (target == Target.KEYSTROKES) {
                var bounds = Keystrokes.bounds(UiRuntime.settings().hud.keystrokes, width, height);
                setBounds(bounds.x(), bounds.y(), bounds.width(), bounds.height());
                Keystrokes.draw(r.ctx(), bounds, r.alpha(), selected == this);
            } else if (target == Target.MUSIC) {
                var bounds = MusicOverlay.bounds(client, access, width, height);
                setBounds(bounds.x(), bounds.y(), bounds.width(), MusicOverlayLayout.HEIGHT);
                MusicOverlay.preview(r.ctx(), bounds, r.alpha(), selected == this);
            } else {
                InfoOverlay.Content content = InfoOverlay.content(client, access);
                var at = InfoOverlayLayout.resolve(UiRuntime.settings().hud.overlay, width, height, content.width(), InfoOverlay.HEIGHT);
                setBounds(at.x(), at.y(), content.width(), InfoOverlay.HEIGHT);
                InfoOverlay.draw(r.ctx(), content, x, y, r.alpha(), selected == this);
            }
            if (dragging || isHovered(r)) {
                r.screen().requestPointer();
            }
        }
    }
}

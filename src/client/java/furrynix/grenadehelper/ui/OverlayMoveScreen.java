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
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhComponent;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.GhScreen;
import furrynix.grenadehelper.ui.core.GlassRenderer;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.ui.core.ThemeTokens;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.widget.GhButton;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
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
    private int cardW;
    private final boolean hasTikTok;
    private float previewScale = 1;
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
        hasTikTok = focus == Target.TIKTOK || hud.tiktokEnabled && WindowsDisplay.supported();
        if (focus != Target.INFO && hud.overlay.enabled) root.add(new Handle(Target.INFO));
        if (focus != Target.MUSIC && hud.music.enabled) root.add(new Handle(Target.MUSIC));
        if (focus != Target.KEYSTROKES && hud.keystrokes.enabled && hud.keystrokes.hasElements()) {
            root.add(new Handle(Target.KEYSTROKES));
        }
        if (focus != Target.TIKTOK && hasTikTok) root.add(new Handle(Target.TIKTOK));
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
            if (selected.target == Target.TIKTOK) {
                var hud = UiRuntime.settings().hud;
                hud.tiktokWidth = 108;
                hud.tiktokHeight = 192;
            }
        }
        markDirty();
    }

    private void moveTo(int x, int y) {
        if (selected.target == Target.MUSIC) {
            MusicOverlayLayout.place(UiRuntime.settings().hud.music, x, y, width, height);
        } else {
            int screenW = width, screenH = height, w = selected.w(), h = selected.h();
            if (selected.target == Target.TIKTOK) {
                var view = viewport();
                var bounds = view.resolve(UiRuntime.settings().hud);
                screenW = view.width();
                screenH = view.height();
                w = bounds.width();
                h = bounds.height();
            }
            if ((selected.target == Target.KEYSTROKES || selected.target == Target.TIKTOK) && selected.dragging) {
                x = Keystrokes.snap(x, screenW - w);
                y = Keystrokes.snap(y, screenH - h);
            }
            InfoOverlayLayout.place(selected.placement(), x, y, screenW, screenH, w, h);
        }
        markDirty();
    }

    @Override
    protected void layoutScreen() {
        root.setBounds(0, 0, width, height);
        selected.dragging = false;
        cardW = Math.min(CARD_W, width - 16);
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

    private TikTokLayout.Viewport viewport() {
        return TikTokLayout.Viewport.of(client.getWindow(), UiRuntime.settings().hud);
    }

    private void dock(TikTokLayout.Bounds b) {
        int left = b.x(), right = width - b.right();
        int above = b.y(), below = height - b.bottom();
        int side = Math.max(left, right), vertical = Math.max(above, below);
        boolean beside = side >= 166 && (vertical < 92 || side >= CARD_W + 12);
        cardW = Math.min(CARD_W, (beside ? side : width) - 12);
        String hint = selected.target == Target.TIKTOK ? "fc.ui.tiktok.resize_hint" : "fc.ui.overlay.move_hint";
        hintLines = wrap(Tr.t(hint), Fonts.Kind.BODY, cardW - PAD * 2);
        cardH = PAD * 2 + 34 + hintLines.size() * Fonts.Kind.BODY.lineHeight + BUTTON_H;
        int space = beside ? height : vertical;
        if (cardH + 12 > space) {
            hintLines = List.of();
            cardH = BUTTON_H + 10;
        }
        // A nearly full-screen frame leaves no free edge. Fit its preview above a compact dock.
        previewScale = 1;
        if (space < cardH + 8) {
            previewScale = (height - cardH - 10F) / height;
            cardX = (width - cardW) / 2;
            cardY = height - cardH - 4;
        } else {
            cardX = beside ? (left > right ? (left - cardW) / 2 : b.right() + (right - cardW) / 2) : (width - cardW) / 2;
            cardY = beside ? (height - cardH) / 2 : (above > below ? (above - cardH) / 2 : b.bottom() + (below - cardH) / 2);
        }
        int half = (cardW - 16) / 2;
        int by = cardY + cardH - BUTTON_H - (hintLines.isEmpty() ? 5 : PAD);
        reset.setBounds(cardX + 6, by, half, BUTTON_H);
        done.setBounds(cardX + cardW - half - 6, by, half, BUTTON_H);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // No blur and no menu scrim: the HUD underneath must stay readable while positioning.
    }

    @Override
    protected void renderScreen(GhRender r) {
        ThemeTokens t = r.theme();
        r.ctx().fill(-32, -32, width + 32, height + 32, r.c(Colors.pct(0x05070C, 38)));
        if (hasTikTok) dock(viewport().resolve(UiRuntime.settings().hud));
        drawControls(r, t);
        root.render(r);
    }

    private void drawControls(GhRender r, ThemeTokens t) {
        // Drawn over the live HUD without blur, so the card needs a near-opaque base to stay readable.
        Surfaces.dialog(r.ctx(), t, cardX, cardY, cardW, cardH, 10, true, r.alpha());
        if (hintLines.isEmpty()) return;
        String title = Tr.t(switch (selected.target) {
            case TIKTOK -> "fc.ui.tiktok.move";
            case MUSIC -> "fc.ui.music.move_title";
            case KEYSTROKES -> "fc.ui.keystrokes.move";
            case INFO -> "fc.ui.overlay.move_title";
        });
        var font = Fonts.width(title, Fonts.Kind.TITLE) <= cardW - PAD * 2 ? Fonts.Kind.TITLE
                : Fonts.width(title, Fonts.Kind.BODY) <= cardW - PAD * 2 ? Fonts.Kind.BODY : Fonts.Kind.BADGE;
        Fonts.drawCentered(r.ctx(), title, font, cardX + PAD, cardY + PAD, Fonts.Kind.TITLE.lineHeight, r.c(t.textPrimary));
        int ly = cardY + PAD + Fonts.Kind.TITLE.lineHeight + 6;
        for (String line : hintLines) {
            Fonts.drawCentered(r.ctx(), line, Fonts.Kind.BODY, cardX + PAD, ly, Fonts.Kind.BODY.lineHeight, r.c(t.textSecondary));
            ly += Fonts.Kind.BODY.lineHeight;
        }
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
            if (selected.target == Target.TIKTOK) {
                var b = viewport().resolve(UiRuntime.settings().hud);
                moveTo(b.x() + dx, b.y() + dy);
            } else {
                moveTo(selected.x() + dx, selected.y() + dy);
            }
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
        private int grip;
        private float dragScale;
        private TikTokLayout.Bounds start;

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
            if (target == Target.TIKTOK) {
                grip = new TikTokLayout.Bounds(x, y, w, h).grip(mouse.x(), mouse.y());
                start = viewport().resolve(UiRuntime.settings().hud);
                dragScale = previewScale;
                grabX = mouse.x();
                grabY = mouse.y();
            }
            dragging = true;
            screen().captureMouse(this);
            return true;
        }

        @Override
        public boolean mouseDragged(GhMouse mouse, double dx, double dy) {
            if (dragging && target == Target.TIKTOK) {
                int offsetX = (int) Math.round((mouse.x() - grabX) / dragScale);
                int offsetY = (int) Math.round((mouse.y() - grabY) / dragScale);
                if (grip == 0) {
                    moveTo(start.x() + offsetX, start.y() + offsetY);
                } else {
                    var view = viewport();
                    view.save(UiRuntime.settings().hud, view.resize(start, grip, offsetX, offsetY, mouse.shift()));
                    markDirty();
                }
            } else if (dragging) {
                moveTo((int) Math.round(mouse.x() - grabX), (int) Math.round(mouse.y() - grabY));
            }
            return true;
        }

        @Override
        public boolean mouseReleased(GhMouse mouse) {
            dragging = false;
            return true;
        }

        private void preview(GhRender r, TikTokLayout.Bounds b) {
            var t = r.theme();
            int radius = Math.min(10, t.cardRadius);
            int hover = dragging ? grip : b.grip(r.mouseX(), r.mouseY());
            GlassRenderer.panel(r.ctx(), x, y, w, h, radius, r.c(Colors.withAlpha(t.shell, 212)));
            GlassRenderer.ring(r.ctx(), x, y, w, h, radius, r.c(selected == this ? t.focus : t.strokeDefault));
            Fonts.drawCenteredBoth(r.ctx(), Tr.t("fc.ui.module.tiktok"), Fonts.Kind.BODY, x, y, w, h, r.c(t.textPrimary));
            if (dragging) {
                int scale = client.getWindow().getScaleFactor();
                var actual = viewport().resolve(UiRuntime.settings().hud);
                String size = actual.width() * scale + " × " + actual.height() * scale;
                Fonts.drawCenteredBoth(r.ctx(), size, Fonts.Kind.BADGE, x, y + 13, w, h, r.c(t.accentText));
            }
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    if (i == 1 && j == 1) continue;
                    int cx = x + 3 + i * (w - 6) / 2, cy = y + 3 + j * (h - 6) / 2;
                    boolean active = b.grip(cx, cy) == hover;
                    int size = active ? 6 : 4;
                    GlassRenderer.panel(r.ctx(), cx - size / 2, cy - size / 2, size, size, 2,
                            r.c(active ? t.accent : t.textSecondary));
                }
            }
            if (dragging || isHovered(r)) {
                r.screen().requestCursor(switch (hover) {
                    case TikTokLayout.TOP, TikTokLayout.BOTTOM -> StandardCursors.RESIZE_NS;
                    case TikTokLayout.LEFT, TikTokLayout.RIGHT -> StandardCursors.RESIZE_EW;
                    default -> StandardCursors.RESIZE_ALL;
                });
            }
        }

        @Override
        public void render(GhRender r) {
            if (target == Target.TIKTOK) {
                var bounds = viewport().resolve(UiRuntime.settings().hud);
                int margin = Math.round(width * (1 - previewScale) / 2);
                setBounds(margin + Math.round(bounds.x() * previewScale), Math.round(bounds.y() * previewScale),
                        Math.round(bounds.width() * previewScale), Math.round(bounds.height() * previewScale));
                preview(r, new TikTokLayout.Bounds(x, y, w, h));
                return;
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

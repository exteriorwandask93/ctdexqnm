package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Surfaces;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Colors;
import furrynix.grenadehelper.ui.core.Easing;
import furrynix.grenadehelper.ui.core.Fonts;
import furrynix.grenadehelper.ui.core.GhRender;
import furrynix.grenadehelper.ui.core.ThemeTokens;

import java.util.ArrayList;
import java.util.List;

/**
 * Toasts (§3.4): 240×24, radius 6, 3 px semantic bar, max 3 stacked (4 px gap). In 180 ms (y −6→0), hold 3200 ms
 * (errors 5000 ms), out 220 ms. Optional action link such as "Undo" or "Retry".
 */
public final class GhToastHost {
    public enum Kind { SUCCESS, WARNING, ERROR, INFO }

    private static final int WIDTH = 240;
    private static final int HEIGHT = 24;
    private static final int GAP = 4;
    private static final int MAX = 3;
    private static final long IN_MS = 180L;
    private static final long OUT_MS = 220L;

    private final List<Toast> toasts = new ArrayList<>();
    private int anchorRight;
    private int anchorTop;

    private static final class Toast {
        final String message;
        final Kind kind;
        final String actionLabel;
        final Runnable action;
        final long created;
        final long hold;
        long dismissedAt = -1L;
        int x;
        int y;
        int actionX = -1;

        Toast(String message, Kind kind, String actionLabel, Runnable action) {
            this.message = message;
            this.kind = kind;
            this.actionLabel = actionLabel;
            this.action = action;
            this.created = AnimClock.now();
            this.hold = kind == Kind.ERROR ? 5000L : 3200L;
        }

        long end() {
            return dismissedAt >= 0 ? dismissedAt : created + IN_MS + hold;
        }
    }

    public void setAnchor(int right, int top) {
        anchorRight = right;
        anchorTop = top;
    }

    public void show(String message, Kind kind) {
        show(message, kind, null, null);
    }

    public void show(String message, Kind kind, String actionLabel, Runnable action) {
        long now = AnimClock.now();
        toasts.removeIf(t -> now > t.end() + OUT_MS);
        List<Toast> live = toasts.stream().filter(t -> t.dismissedAt < 0).toList();
        if (live.size() >= MAX) {
            live.get(0).dismissedAt = now;
        }
        toasts.add(new Toast(message, kind, actionLabel, action));
    }

    private static int color(ThemeTokens t, Kind kind) {
        return switch (kind) {
            case SUCCESS -> t.success;
            case WARNING -> t.warning;
            case ERROR -> t.danger;
            case INFO -> t.accentText;
        };
    }

    /** @return true when a toast action consumed the click. */
    public boolean mouseClicked(double mx, double my) {
        for (int i = toasts.size() - 1; i >= 0; i--) {
            Toast toast = toasts.get(i);
            if (toast.dismissedAt >= 0) {
                continue;
            }
            if (mx >= toast.x && mx < toast.x + WIDTH && my >= toast.y && my < toast.y + HEIGHT) {
                if (toast.action != null && toast.actionX >= 0 && mx >= toast.actionX - 4) {
                    toast.action.run();
                }
                toast.dismissedAt = AnimClock.now();
                return true;
            }
        }
        return false;
    }

    public void render(GhRender r) {
        long now = AnimClock.now();
        toasts.removeIf(t -> now > t.end() + OUT_MS);
        ThemeTokens t = r.theme();
        int y = anchorTop;
        int x = anchorRight - WIDTH;
        for (int i = toasts.size() - 1; i >= 0; i--) {
            Toast toast = toasts.get(i);
            float in = AnimClock.reduceMotion() ? 1F : Easing.OUT_CUBIC.clampedApply((now - toast.created) / (float) IN_MS);
            float out = now <= toast.end() ? 1F : 1F - Easing.IN_CUBIC.clampedApply((now - toast.end()) / (float) OUT_MS);
            float a = in * out * r.alpha();
            if (a <= 0.01F) {
                continue;
            }
            int ty = y + Math.round(-6F * (1F - in));
            toast.x = x;
            toast.y = ty;
            int accent = color(t, toast.kind);
            Surfaces.popover(r.ctx(), t, x, ty, WIDTH, HEIGHT, 6, a);
            r.ctx().fill(x + 4, ty + 5, x + 7, ty + HEIGHT - 5, Colors.mulAlpha(accent, a));
            int textRight = x + WIDTH - 8;
            toast.actionX = -1;
            if (toast.actionLabel != null) {
                int aw = Fonts.width(toast.actionLabel, Fonts.Kind.CAPTION);
                toast.actionX = x + WIDTH - 8 - aw;
                boolean hover = r.over(toast.actionX - 4, ty, aw + 8, HEIGHT);
                if (hover) {
                    r.screen().requestPointer();
                }
                Fonts.drawCentered(r.ctx(), toast.actionLabel, Fonts.Kind.CAPTION, toast.actionX, ty, HEIGHT,
                        Colors.mulAlpha(hover ? t.textPrimary : t.accentText, a));
                textRight = toast.actionX - 8;
            }
            String shown = Fonts.ellipsize(toast.message, Fonts.Kind.CAPTION, textRight - (x + 12));
            if (!shown.equals(toast.message) && r.over(x, ty, WIDTH, HEIGHT)) {
                r.screen().requestTooltip(null, toast.message);
            }
            Fonts.drawCentered(r.ctx(), shown, Fonts.Kind.CAPTION, x + 12, ty, HEIGHT, Colors.mulAlpha(t.textPrimary, a));
            y += Math.round((HEIGHT + GAP) * out);
        }
    }
}

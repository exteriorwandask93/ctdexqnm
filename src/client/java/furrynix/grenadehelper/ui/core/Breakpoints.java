package furrynix.grenadehelper.ui.core;

/** Shell sizing and responsive breakpoints (§3.2); all values are GUI-scaled px. */
public final class Breakpoints {
    public static final int MAX_SHELL_W = 1040;
    public static final int MAX_SHELL_H = 620;

    private Breakpoints() {
    }

    public enum Size { XS, S, M, L }

    public record ShellLayout(int x, int y, int w, int h, int radius, Size size, boolean dense,
                              boolean inspectorDocked, int rowH, int controlH) {
        /** Too narrow for the labelled sidebar: the window keeps it as an icon rail. */
        public boolean iconRail() {
            return size == Size.S || size == Size.XS;
        }
    }

    public static ShellLayout compute(int screenW, int screenH, boolean compactDensity) {
        int margin = screenW >= 640 && screenH >= 360 ? 16 : 4;
        int w = Math.min(screenW - margin * 2, MAX_SHELL_W);
        int h = Math.min(screenH - margin * 2, MAX_SHELL_H);
        int radius = 10;
        if (screenW - margin * 2 < 400) {
            w = screenW;
            h = screenH;
            radius = 0;
        }
        int x = (screenW - w) / 2;
        int y = (screenH - h) / 2;
        // Breakpoints use the scaled window width so the GUI-scale table in §3.2 holds (1080p: scale 2 → L, 3 → M, 4 → S).
        Size size = screenW >= 892 ? Size.L : screenW >= 640 ? Size.M : screenW >= 480 ? Size.S : Size.XS;
        boolean dense = h < 300 || compactDensity;
        int rowH = dense || size == Size.XS ? 22 : 28;
        int controlH = dense ? 18 : 20;
        return new ShellLayout(x, y, w, h, radius, size, dense, size == Size.L, rowH, controlH);
    }
}

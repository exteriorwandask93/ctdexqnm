package furrynix.grenadehelper.ui.core;

import furrynix.grenadehelper.config.UiSettings.FontFace;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Typography from §2.3. Every measurement goes through the styled {@link Text}
 * ({@code TextRenderer#getWidth(StringVisitable)}), never the plain string, because widths differ per font.
 */
public final class Fonts {
    public static final String ELLIPSIS = "…";
    private static final int CACHE_LIMIT = 512;
    private static final Map<String, Integer> WIDTH_CACHE = new LinkedHashMap<>(CACHE_LIMIT, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > CACHE_LIMIT;
        }
    };
    private static FontFace cachedFace;

    private Fonts() {
    }

    public enum Kind {
        TITLE("ui_title", 12F, 16, 0.7275F),
        HEADER("ui_header", 8F, 12, 0.7275F),
        BODY("ui_body", 9F, 13, 0.7275F),
        CAPTION("ui_caption", 8F, 11, 0.7275F),
        MONO("ui_mono", 8F, 11, 0.73F),
        BADGE("ui_badge", 7F, 9, 0.7275F);

        private final String path;
        public final float size;
        public final int lineHeight;
        private final float capRatio;
        private final Map<FontFace, Style> styles = new EnumMap<>(FontFace.class);

        Kind(String path, float size, int lineHeight, float capRatio) {
            this.path = path;
            this.size = size;
            this.lineHeight = lineHeight;
            this.capRatio = capRatio;
        }

        Style style(FontFace face) {
            Style style = styles.get(face);
            if (style == null) {
                Identifier id = Identifier.of("furrynixclient", path(face));
                style = Style.EMPTY.withFont(new StyleSpriteSource.Font(id));
                styles.put(face, style);
            }
            return style;
        }

        String path(FontFace face) {
            if (face == FontFace.INTER) {
                return path;
            }
            String family = face == FontFace.JETBRAINS ? "jetbrains_mono" : face.name().toLowerCase(Locale.ROOT);
            return family + switch (path) {
                case "ui_mono" -> "_caption";
                default -> path.substring(2);
            };
        }

        /** Height of capital letters in GUI px. */
        public float capHeight() {
            return custom() ? size * capRatio : 7F;
        }
    }

    public static boolean custom() {
        return UiRuntime.settings().theme.font != FontFace.VANILLA;
    }

    public static TextRenderer renderer() {
        return MinecraftClient.getInstance().textRenderer;
    }

    public static MutableText text(String value, Kind kind) {
        MutableText text = Text.literal(value == null ? "" : value);
        FontFace face = UiRuntime.settings().theme.font;
        return face == FontFace.VANILLA ? text : text.setStyle(kind.style(face));
    }

    public static int width(String value, Kind kind) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        FontFace face = UiRuntime.settings().theme.font;
        if (face != cachedFace) {
            WIDTH_CACHE.clear();
            cachedFace = face;
        }
        String key = kind.ordinal() + "\u0000" + value;
        Integer cached = WIDTH_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        int measured = renderer().getWidth(text(value, kind));
        WIDTH_CACHE.put(key, measured);
        return measured;
    }

    public static void clearCache() {
        WIDTH_CACHE.clear();
    }

    /** Truncates with a trailing ellipsis so the styled width fits {@code maxWidth}. */
    public static String ellipsize(String value, Kind kind, int maxWidth) {
        if (value == null) {
            return "";
        }
        if (width(value, kind) <= maxWidth) {
            return value;
        }
        if (maxWidth <= width(ELLIPSIS, kind)) {
            return "";
        }
        int low = 0;
        int high = value.length();
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (width(value.substring(0, mid) + ELLIPSIS, kind) <= maxWidth) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return value.substring(0, low).stripTrailing() + ELLIPSIS;
    }

    public static boolean isTruncated(String value, Kind kind, int maxWidth) {
        return value != null && width(value, kind) > maxWidth;
    }

    /** Keeps the start and end of long paths: "C:\…\furrynixclient\access.json". */
    public static String middleEllipsize(String value, Kind kind, int maxWidth) {
        if (value == null || width(value, kind) <= maxWidth) {
            return value == null ? "" : value;
        }
        int keepEnd = value.length() / 2;
        while (keepEnd > 4) {
            int keepStart = Math.max(3, keepEnd / 3);
            String candidate = value.substring(0, keepStart) + ELLIPSIS + value.substring(value.length() - keepEnd);
            if (width(candidate, kind) <= maxWidth) {
                return candidate;
            }
            keepEnd--;
        }
        return ellipsize(value, kind, maxWidth);
    }

    public static void draw(DrawContext context, String value, Kind kind, float x, float y, int color) {
        if (value == null || value.isEmpty() || Colors.alpha(color) < 4) {
            return;
        }
        // Snap the baseline after menu transitions, button scaling and scrolling have transformed it.
        var m = context.getMatrices();
        int scale = MinecraftClient.getInstance().getWindow().getScaleFactor();
        int ix = Math.round(x);
        int iy = Math.round(y);
        float dx = snap(m.m00() * x + m.m10() * (y + 7) + m.m20(), scale)
                - (m.m00() * ix + m.m10() * (iy + 7) + m.m20());
        float dy = snap(m.m01() * x + m.m11() * (y + 7) + m.m21(), scale)
                - (m.m01() * ix + m.m11() * (iy + 7) + m.m21());
        if (dx == 0 && dy == 0) {
            context.drawText(renderer(), text(value, kind), ix, iy, color, false);
            return;
        }
        m.pushMatrix();
        try {
            m.translateLocal(dx, dy);
            context.drawText(renderer(), text(value, kind), ix, iy, color, false);
        } finally {
            m.popMatrix();
        }
    }

    static float snap(float position, int scale) {
        return Math.round(position * scale) / (float) scale;
    }

    /** Draws so the capital letters are vertically centred inside [boxY, boxY + boxH). */
    public static void drawCentered(DrawContext context, String value, Kind kind, int x, int boxY, int boxH, int color) {
        draw(context, value, kind, x, centerY(kind, boxY, boxH), color);
    }

    public static void drawCenteredBoth(DrawContext context, String value, Kind kind, int boxX, int boxY, int boxW, int boxH, int color) {
        int textW = width(value, kind);
        draw(context, value, kind, boxX + (boxW - textW) / 2F, centerY(kind, boxY, boxH), color);
    }

    public static float centerY(Kind kind, int boxY, int boxH) {
        return boxY + (boxH + kind.capHeight()) / 2F - 7F;
    }
}

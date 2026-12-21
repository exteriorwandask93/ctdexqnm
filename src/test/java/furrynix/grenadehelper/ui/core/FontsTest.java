package furrynix.grenadehelper.ui.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import furrynix.grenadehelper.config.UiSettings.FontFace;
import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FontsTest {
    private static final String SAMPLE = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя"
            + "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz 0.16° · — … ₽ № 100%";

    private static InputStream resource(String name) {
        InputStream stream = FontsTest.class.getResourceAsStream("/assets/furrynixclient/font/" + name);
        assertNotNull(stream, name);
        return stream;
    }

    @Test
    void allRolesHaveCyrillicAndFitTheirLineAtEachGuiScale() throws Exception {
        Map<String, Font> fonts = new HashMap<>();
        FontRenderContext context = new FontRenderContext(null, true, true);
        for (FontFace face : FontFace.values()) {
            if (face == FontFace.VANILLA) {
                continue;
            }
            for (Fonts.Kind kind : Fonts.Kind.values()) {
                String path = kind.path(face);
                JsonObject provider;
                try (InputStream stream = resource(path + ".json")) {
                    JsonObject font = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                    provider = font.getAsJsonArray("providers").get(0).getAsJsonObject();
                }
                assertEquals("ttf", provider.get("type").getAsString());
                String file = provider.get("file").getAsString().substring("furrynixclient:".length());
                if (!fonts.containsKey(file)) {
                    try (InputStream stream = resource(file)) {
                        Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
                        assertTrue(font.getFamily().startsWith("Furrynix Client "), file);
                        assertEquals(-1, font.canDisplayUpTo(SAMPLE), file);
                        fonts.put(file, font);
                    }
                }
                float sampling = provider.get("oversample").getAsFloat();
                assertTrue(sampling >= 6 && sampling <= 8, path);
                float size = Math.round(provider.get("size").getAsFloat() * sampling) / sampling;
                float shift = provider.getAsJsonArray("shift").get(1).getAsFloat();
                var bounds = fonts.get(file).deriveFont(size).createGlyphVector(context, SAMPLE).getVisualBounds();
                for (int scale = 2; scale <= 4; scale++) {
                    float baseline = Fonts.snap(Fonts.centerY(kind, 0, kind.lineHeight) + 7, scale);
                    assertEquals(Math.round(baseline * scale), baseline * scale, 0.0001F);
                    assertTrue(baseline + shift + bounds.getMinY() >= 0, path + " ascender at " + scale);
                    assertTrue(baseline + shift + bounds.getMaxY() <= kind.lineHeight, path + " descender at " + scale);
                }
            }
        }
    }

    @Test
    void glyphFilterPreservesStemCoverageAndDoesNotBleedBetweenRows() {
        ByteBuffer glyph = ByteBuffer.wrap(new byte[] {0, 0, (byte) 255, 0, 0, 0});
        GlyphCoverage.filter(glyph, 3, 2);
        assertArrayEquals(new byte[] {0, 48, (byte) 143, 0, 16, 48}, glyph.array());
    }
}

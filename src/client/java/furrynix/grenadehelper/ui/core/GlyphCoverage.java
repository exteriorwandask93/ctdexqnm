package furrynix.grenadehelper.ui.core;

import java.nio.ByteBuffer;

/** Minecraft samples TTF atlases with NEAREST. Filter coverage once at bake time, not on every draw. */
public final class GlyphCoverage {
    private GlyphCoverage() {
    }

    public static void filter(ByteBuffer pixels, int width, int height) {
        for (int y = 0; y < height; y++) {
            smooth(pixels, y * width, 1, width);
        }
        for (int x = 0; x < width; x++) {
            smooth(pixels, x, width, height);
        }
    }

    // A three-tap tent at 6x gives sub-pixel antialiasing without blurring adjacent stems together.
    private static void smooth(ByteBuffer pixels, int offset, int stride, int count) {
        int current = pixels.get(offset) & 255;
        int previous = current;
        for (int i = 0; i < count; i++, offset += stride) {
            int next = i + 1 == count ? current : pixels.get(offset + stride) & 255;
            pixels.put(offset, (byte) ((previous + 2 * current + next + 2) >> 2));
            previous = current;
            current = next;
        }
    }
}

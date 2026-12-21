package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandOutlineTest {
    private static final int ACCENT = 0xFF0088FF;
    private static final int SECONDARY = 0xFFFF3388;
    private final ByteBuffer block = ByteBuffer.allocate(48).order(ByteOrder.nativeOrder());
    private final UiSettings.Outline settings = new UiSettings.Outline();

    @Test
    void std140BlockUsesFramebufferPixelsAndIndependentOpacity() {
        settings.thickness = 4;
        settings.opacity = 37;
        HandOutline.writeUniforms(block, settings, ACCENT, SECONDARY, false);
        assertEquals(48, block.remaining());
        assertColor(0, ACCENT);
        assertEquals(0.37F, block.getFloat(12));
        assertColor(16, ACCENT);
        assertEquals(0F, block.getFloat(28));
        assertEquals(4F, block.getFloat(32));

        settings.colorMode = UiSettings.EffectColor.CUSTOM;
        settings.color = "#FE2031";
        HandOutline.writeUniforms(block, settings, ACCENT, SECONDARY, false);
        assertColor(0, 0xFFFE2031);
        assertColor(16, 0xFFFE2031);
    }

    @Test
    void reduceMotionKeepsBothGradientStopsButFreezesThePhase() {
        settings.colorMode = UiSettings.EffectColor.GRADIENT;
        HandOutline.writeUniforms(block, settings, ACCENT, SECONDARY, false);
        assertTrue(block.getFloat(28) > 0F);
        HandOutline.writeUniforms(block, settings, ACCENT, SECONDARY, true);
        assertColor(0, ACCENT);
        assertColor(16, SECONDARY);
        assertEquals(0F, block.getFloat(28));
    }

    @Test
    void defaultMonochromeThemeStillHasVisibleGradientContrast() {
        settings.colorMode = UiSettings.EffectColor.GRADIENT;
        HandOutline.writeUniforms(block, settings, 0xFFFFFFFF, 0xFFFFFFFF, false);
        assertColor(0, 0xFFFFFFFF);
        assertColor(16, 0xFF808080);
    }

    @Test
    void neonBoostsGlowAndOnlyFillTintsTheModel() {
        settings.style = UiSettings.OutlineStyle.CRISP;
        settings.glow = 100;
        HandOutline.writeUniforms(block, settings, ACCENT, SECONDARY, false);
        float crisp = block.getFloat(36);
        assertTrue(crisp > 0F);
        assertEquals(0F, block.getFloat(40));

        settings.style = UiSettings.OutlineStyle.NEON;
        HandOutline.writeUniforms(block, settings, ACCENT, SECONDARY, false);
        assertTrue(block.getFloat(36) > crisp);
        assertEquals(0F, block.getFloat(40));

        settings.style = UiSettings.OutlineStyle.FILL;
        settings.glow = 0;
        HandOutline.writeUniforms(block, settings, ACCENT, SECONDARY, false);
        assertEquals(0F, block.getFloat(36));
        assertTrue(block.getFloat(40) > 0F && block.getFloat(40) < 1F);
    }

    private void assertColor(int offset, int rgb) {
        assertEquals((rgb >> 16 & 255) / 255F, block.getFloat(offset));
        assertEquals((rgb >> 8 & 255) / 255F, block.getFloat(offset + 4));
        assertEquals((rgb & 255) / 255F, block.getFloat(offset + 8));
    }
}

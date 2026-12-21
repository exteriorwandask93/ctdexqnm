package furrynix.grenadehelper.hud;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.*;

class TikTokInteractionTest {
    @Test
    void onlyActiveOwnedEdgeFocusSuppressesPause() {
        assertTrue(TikTokOverlay.sharedFocus(true, true, true));
        assertFalse(TikTokOverlay.sharedFocus(false, true, true));
        assertFalse(TikTokOverlay.sharedFocus(true, false, true));
        assertFalse(TikTokOverlay.sharedFocus(true, true, false));
        assertFalse(TikTokOverlay.sharedFocus(false, false, false));
    }

    @Test
    void recognizesOnlyTheExactExitEvent() {
        assertTrue(TikTokBridge.isExitEvent("EXIT_INTERACT"));
        assertFalse(TikTokBridge.isExitEvent("INTERACTIVE"));
        assertFalse(TikTokBridge.isExitEvent("EXIT_INTERACT more"));
        assertFalse(TikTokBridge.isExitEvent(null));
    }

    @Test
    void mapsGlfwToggleKeysToWindowsVirtualKeys() {
        assertEquals(0x4B, TikTokOverlay.virtualKey(GLFW.GLFW_KEY_K));
        assertEquals(0x35, TikTokOverlay.virtualKey(GLFW.GLFW_KEY_5));
        assertEquals(0x7B, TikTokOverlay.virtualKey(GLFW.GLFW_KEY_F12));
        assertEquals(0x63, TikTokOverlay.virtualKey(GLFW.GLFW_KEY_KP_3));
        assertEquals(0xA3, TikTokOverlay.virtualKey(GLFW.GLFW_KEY_RIGHT_CONTROL));
        assertEquals(0x1B, TikTokOverlay.virtualKey(GLFW.GLFW_KEY_ESCAPE));
        assertEquals(0, TikTokOverlay.virtualKey(GLFW.GLFW_KEY_UNKNOWN));
        assertEquals(0, TikTokOverlay.virtualKey(0));
    }
}

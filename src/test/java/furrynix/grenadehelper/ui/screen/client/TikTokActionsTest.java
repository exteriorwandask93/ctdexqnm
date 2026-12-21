package furrynix.grenadehelper.ui.screen.client;

import furrynix.grenadehelper.ui.core.AnimClock;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TikTokActionsTest {
    @Test
    void logoutRequiresASecondActivationWithinFourSeconds() {
        var calls = new AtomicInteger();
        var button = HudCards.logoutButton(calls::incrementAndGet);
        try {
            AnimClock.setOverrideNow(100);
            button.activate();
            assertTrue(button.armed());
            AnimClock.setOverrideNow(4100);
            assertFalse(button.armed());
            button.activate();
            assertEquals(0, calls.get());
            AnimClock.setOverrideNow(8099);
            button.activate();
            assertEquals(1, calls.get());
            assertFalse(button.armed());
        } finally {
            AnimClock.setOverrideNow(-1);
        }
    }
}

package furrynix.grenadehelper.afk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AntiAfkTimerTest {
    private static final long TICK_MS = 50L;
    private static final long THRESHOLD = AntiAfkTimer.IDLE_THRESHOLD_MS;

    private final AntiAfkTimer timer = new AntiAfkTimer();

    /** Idle ticks from {@code from} (exclusive) to {@code to} (inclusive); returns how many jumps were requested. */
    private int idle(long from, long to) {
        int jumps = 0;
        for (long now = from + TICK_MS; now <= to; now += TICK_MS) {
            if (timer.update(now, true, true, false, true)) {
                jumps++;
            }
        }
        return jumps;
    }

    @Test
    void thresholdIsThreeMinutes() {
        assertEquals(180_000L, AntiAfkTimer.IDLE_THRESHOLD_MS);
    }

    @Test
    void jumpsOnceExactlyWhenTheIdleThresholdIsReached() {
        assertFalse(timer.update(0L, true, true, false, true), "the first tick only starts the idle period");
        assertEquals(0, idle(0L, THRESHOLD - TICK_MS), "no jump before 180 s");
        assertEquals(THRESHOLD - TICK_MS, timer.idleMs(THRESHOLD - TICK_MS));

        assertTrue(timer.update(THRESHOLD, true, true, false, true), "jump at 180 s");
        assertFalse(timer.update(THRESHOLD + TICK_MS, true, true, false, true), "a single jump, not one per tick");
        assertEquals(TICK_MS, timer.idleMs(THRESHOLD + TICK_MS), "the jump starts the next idle period");
    }

    @Test
    void anyActivityResetsTheTimer() {
        timer.update(0L, true, true, false, true);
        idle(0L, THRESHOLD - TICK_MS);

        assertFalse(timer.update(THRESHOLD, true, true, true, true), "activity on the due tick cancels the jump");
        assertEquals(0L, timer.idleMs(THRESHOLD));

        assertEquals(0, idle(THRESHOLD, 2 * THRESHOLD - TICK_MS), "a full 180 s must pass again");
        assertTrue(timer.update(2 * THRESHOLD, true, true, false, true));
    }

    @Test
    void activityShortlyBeforeTheThresholdAlsoResets() {
        timer.update(0L, true, true, false, true);
        idle(0L, 170_000L);
        timer.update(170_050L, true, true, true, true);

        assertEquals(0, idle(170_050L, 170_050L + THRESHOLD - TICK_MS));
        assertTrue(timer.update(170_050L + THRESHOLD, true, true, false, true));
    }

    @Test
    void repeatsEveryCycleWhileThePlayerStaysIdle() {
        timer.update(0L, true, true, false, true);

        assertEquals(1, idle(0L, THRESHOLD));
        assertEquals(1, idle(THRESHOLD, 2 * THRESHOLD));
        assertEquals(3, idle(2 * THRESHOLD, 5 * THRESHOLD));
        assertEquals(0, idle(5 * THRESHOLD, 6 * THRESHOLD - TICK_MS));
    }

    @Test
    void anUnsafeJumpIsHeldUntilItBecomesPossible() {
        timer.update(0L, true, true, false, true);
        idle(0L, THRESHOLD - TICK_MS);

        // Airborne, riding or paused when the threshold passes: nothing happens yet.
        for (long now = THRESHOLD; now < THRESHOLD + 5_000L; now += TICK_MS) {
            assertFalse(timer.update(now, true, true, false, false));
        }
        assertTrue(timer.update(THRESHOLD + 5_000L, true, true, false, true), "fires on the first safe tick");
        assertFalse(timer.update(THRESHOLD + 5_050L, true, true, false, true));
        assertEquals(0, idle(THRESHOLD + 5_050L, 2 * THRESHOLD + 5_000L - TICK_MS), "next cycle counts from the jump");
        assertTrue(timer.update(2 * THRESHOLD + 5_000L, true, true, false, true));
    }

    @Test
    void disabledNeverJumpsAndEnablingStartsAFreshPeriod() {
        for (long now = 0L; now <= 3 * THRESHOLD; now += TICK_MS) {
            assertFalse(timer.update(now, false, true, false, true));
        }
        assertFalse(timer.counting());
        assertEquals(0L, timer.idleMs(3 * THRESHOLD));

        long enabledAt = 3 * THRESHOLD + TICK_MS;
        assertFalse(timer.update(enabledAt, true, true, false, true), "idle time before enabling does not count");
        assertEquals(0, idle(enabledAt, enabledAt + THRESHOLD - TICK_MS));
        assertTrue(timer.update(enabledAt + THRESHOLD, true, true, false, true));
    }

    @Test
    void leavingTheWorldResetsTheTimer() {
        timer.update(0L, true, true, false, true);
        idle(0L, THRESHOLD - TICK_MS);

        assertFalse(timer.update(THRESHOLD, true, false, false, false), "no player, no jump");
        assertFalse(timer.update(THRESHOLD + TICK_MS, true, true, false, true), "rejoining starts over");
        assertEquals(0, idle(THRESHOLD + TICK_MS, 2 * THRESHOLD));
        assertTrue(timer.update(2 * THRESHOLD + TICK_MS, true, true, false, true));
    }

    @Test
    void aClockThatMovesBackwardsRestartsInsteadOfJumping() {
        timer.update(1_000_000L, true, true, false, true);

        assertFalse(timer.update(500_000L, true, true, false, true));
        assertEquals(0L, timer.idleMs(500_000L));
        assertEquals(0, idle(500_000L, 500_000L + THRESHOLD - TICK_MS));
        assertTrue(timer.update(500_000L + THRESHOLD, true, true, false, true));
    }

    @Test
    void resetStopsCounting() {
        timer.update(0L, true, true, false, true);
        idle(0L, THRESHOLD - TICK_MS);
        timer.reset();

        assertFalse(timer.update(THRESHOLD, true, true, false, true));
        assertEquals(0L, timer.idleMs(THRESHOLD));
    }
}

package furrynix.grenadehelper.auth;

import org.junit.jupiter.api.Test;

import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionClockTest {
    @Test
    void advancesFromMonotonicClockWhenWallClockMovesBackSlightly() {
        AtomicLong wall = new AtomicLong(10_000);
        AtomicLong monotonic = new AtomicLong(0);
        SessionClock clock = new SessionClock(10_000, wall::get, monotonic::get);
        monotonic.set(30_000_000_000L);
        wall.set(10_010);

        assertEquals(OptionalLong.of(10_030), clock.nowSeconds());
    }

    @Test
    void rejectsLargeRuntimeClockRollback() {
        AtomicLong wall = new AtomicLong(10_000);
        AtomicLong monotonic = new AtomicLong(0);
        SessionClock clock = new SessionClock(10_000, wall::get, monotonic::get);
        monotonic.set(30_000_000_000L);
        wall.set(9_800);

        assertTrue(clock.nowSeconds().isEmpty());
    }

    @Test
    void rejectsStartupClockRollbackAgainstPersistedHighWater() {
        SessionClock clock = new SessionClock(10_000, () -> 9_800, () -> 0);
        assertTrue(clock.nowSeconds().isEmpty());
    }
}

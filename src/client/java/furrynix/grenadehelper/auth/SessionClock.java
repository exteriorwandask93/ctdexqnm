package furrynix.grenadehelper.auth;

import java.util.OptionalLong;
import java.util.function.LongSupplier;

/** Combines persisted wall-clock high water with a monotonic in-process clock. */
final class SessionClock {
    private static final long MAX_ROLLBACK_SECONDS = 120L;

    private final LongSupplier wallClockSeconds;
    private final LongSupplier monotonicNanos;
    private final long anchorWallSeconds;
    private final long anchorNanos;
    private long highWaterSeconds;

    SessionClock(long previousHighWater, LongSupplier wallClockSeconds, LongSupplier monotonicNanos) {
        this.wallClockSeconds = wallClockSeconds;
        this.monotonicNanos = monotonicNanos;
        this.anchorWallSeconds = wallClockSeconds.getAsLong();
        this.anchorNanos = monotonicNanos.getAsLong();
        this.highWaterSeconds = Math.max(0L, previousHighWater);
    }

    static SessionClock system(long previousHighWater) {
        return new SessionClock(previousHighWater, () -> System.currentTimeMillis() / 1_000L, System::nanoTime);
    }

    synchronized OptionalLong nowSeconds() {
        long wall = wallClockSeconds.getAsLong();
        long nanos = monotonicNanos.getAsLong() - anchorNanos;
        if (nanos < 0L) {
            return OptionalLong.empty();
        }
        long monotonicEstimate = anchorWallSeconds + nanos / 1_000_000_000L;
        long floor = Math.max(highWaterSeconds, monotonicEstimate);
        if (wall + MAX_ROLLBACK_SECONDS < floor) {
            return OptionalLong.empty();
        }
        highWaterSeconds = Math.max(floor, wall);
        return OptionalLong.of(highWaterSeconds);
    }

    synchronized long highWaterSeconds() {
        return highWaterSeconds;
    }
}

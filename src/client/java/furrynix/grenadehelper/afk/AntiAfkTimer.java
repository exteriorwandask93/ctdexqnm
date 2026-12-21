package furrynix.grenadehelper.afk;

/**
 * Idle timer behind the Anti-AFK jump. Pure logic on a caller-supplied monotonic clock: it reports the tick on which
 * one jump is due and starts the next 180-second cycle from that jump, so an idle player jumps once per cycle.
 */
public final class AntiAfkTimer {
    public static final long IDLE_THRESHOLD_MS = 180_000L;

    private final long thresholdMs;
    private long lastActivityMs;
    private boolean counting;

    public AntiAfkTimer() {
        this(IDLE_THRESHOLD_MS);
    }

    AntiAfkTimer(long thresholdMs) {
        this.thresholdMs = thresholdMs;
    }

    /**
     * Advances the timer by one client tick.
     *
     * @param enabled  the player's Anti-AFK setting
     * @param inGame   a player exists in a loaded world
     * @param activity the player did something this tick (keys, look, clicks, slot change)
     * @param canJump  a jump is safe and would actually happen right now
     * @return true on the single tick a jump should be performed
     */
    public boolean update(long nowMs, boolean enabled, boolean inGame, boolean activity, boolean canJump) {
        if (!enabled || !inGame) {
            counting = false;
            return false;
        }
        if (!counting || activity || nowMs < lastActivityMs) {
            // Switching the feature on, joining a world and any input all start a fresh idle period.
            counting = true;
            lastActivityMs = nowMs;
            return false;
        }
        if (nowMs - lastActivityMs < thresholdMs || !canJump) {
            // Still due while a jump is unsafe: it fires on the first tick it becomes possible.
            return false;
        }
        lastActivityMs = nowMs;
        return true;
    }

    /** Milliseconds without activity, or 0 while the timer is not counting. */
    public long idleMs(long nowMs) {
        return counting ? Math.max(0L, nowMs - lastActivityMs) : 0L;
    }

    public boolean counting() {
        return counting;
    }

    public void reset() {
        counting = false;
    }
}

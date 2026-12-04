package com.example.ck_mobile.utils;

/**
 * Device-local login lockout state.
 *
 * This class keeps the five-attempt / 30-second UX state deterministic across
 * Activity recreation. It is not a security boundary: production brute-force
 * protection must be enforced by Firebase Identity Platform or a trusted backend.
 */
public final class LoginLockoutState {

    private int failedAttempts;
    private long lockedUntilEpochMs;

    public LoginLockoutState(int failedAttempts, long lockedUntilEpochMs) {
        this.failedAttempts = Math.max(0, failedAttempts);
        this.lockedUntilEpochMs = Math.max(0L, lockedUntilEpochMs);
    }

    public static LoginLockoutState restore(int storedAttempts,
                                            long storedLockedUntilEpochMs,
                                            long nowEpochMs,
                                            int maxAttempts,
                                            long lockDurationMs) {
        int attempts = Math.max(0, storedAttempts);
        long lockedUntil = Math.max(0L, storedLockedUntilEpochMs);

        if (lockedUntil > nowEpochMs) {
            return new LoginLockoutState(attempts, lockedUntil);
        }

        // A completed lock period starts a fresh local attempt window.
        if (lockedUntil > 0L) {
            return new LoginLockoutState(0, 0L);
        }

        // Recover safely if the attempt count was persisted but the lock timestamp was not.
        if (maxAttempts > 0 && attempts >= maxAttempts) {
            return new LoginLockoutState(attempts, nowEpochMs + Math.max(1L, lockDurationMs));
        }

        return new LoginLockoutState(attempts, 0L);
    }

    /**
     * Records one failed credential attempt. Returns true when the lockout threshold is reached.
     */
    public boolean recordFailure(long nowEpochMs, int maxAttempts, long lockDurationMs) {
        if (getRemainingLockMs(nowEpochMs) > 0L) return true;

        failedAttempts++;
        if (maxAttempts > 0 && failedAttempts >= maxAttempts) {
            lockedUntilEpochMs = nowEpochMs + Math.max(1L, lockDurationMs);
            return true;
        }
        return false;
    }

    public long getRemainingLockMs(long nowEpochMs) {
        return Math.max(0L, lockedUntilEpochMs - nowEpochMs);
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public long getLockedUntilEpochMs() {
        return lockedUntilEpochMs;
    }

    public void reset() {
        failedAttempts = 0;
        lockedUntilEpochMs = 0L;
    }
}

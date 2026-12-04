package com.example.ck_mobile.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LoginLockoutStateTest {

    private static final int MAX_ATTEMPTS = 5;
    private static final long LOCK_DURATION_MS = 30_000L;

    @Test
    public void restoresFailedAttemptsAfterActivityRecreation() {
        LoginLockoutState restored = LoginLockoutState.restore(3, 0L, 10_000L,
                MAX_ATTEMPTS, LOCK_DURATION_MS);

        assertEquals(3, restored.getFailedAttempts());
        assertEquals(0L, restored.getRemainingLockMs(10_000L));
    }

    @Test
    public void fifthFailedAttemptStartsThirtySecondLock() {
        LoginLockoutState state = new LoginLockoutState(4, 0L);

        assertTrue(state.recordFailure(50_000L, MAX_ATTEMPTS, LOCK_DURATION_MS));
        assertEquals(5, state.getFailedAttempts());
        assertEquals(30_000L, state.getRemainingLockMs(50_000L));
    }

    @Test
    public void restoresRemainingLockTimeAfterActivityRecreation() {
        LoginLockoutState restored = LoginLockoutState.restore(5, 80_000L, 62_000L,
                MAX_ATTEMPTS, LOCK_DURATION_MS);

        assertEquals(5, restored.getFailedAttempts());
        assertEquals(18_000L, restored.getRemainingLockMs(62_000L));
    }

    @Test
    public void expiredLockResetsAttemptCounter() {
        LoginLockoutState restored = LoginLockoutState.restore(5, 80_000L, 80_001L,
                MAX_ATTEMPTS, LOCK_DURATION_MS);

        assertEquals(0, restored.getFailedAttempts());
        assertEquals(0L, restored.getRemainingLockMs(80_001L));
        assertFalse(restored.recordFailure(80_001L, MAX_ATTEMPTS, LOCK_DURATION_MS));
    }

    @Test
    public void negativeRemainingTimeIsClampedToZero() {
        LoginLockoutState state = new LoginLockoutState(1, 5_000L);

        assertEquals(0L, state.getRemainingLockMs(6_000L));
    }

    @Test
    public void inconsistentPersistedThresholdRecoversIntoLockout() {
        LoginLockoutState restored = LoginLockoutState.restore(5, 0L, 100_000L,
                MAX_ATTEMPTS, LOCK_DURATION_MS);

        assertEquals(30_000L, restored.getRemainingLockMs(100_000L));
    }
}

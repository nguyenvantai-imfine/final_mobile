package com.example.ck_mobile.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FaceChallengeStateTest {

    @Test
    public void fullBlinkAndHeadTurnSequenceReachesReady() {
        FaceChallengeState state = new FaceChallengeState();

        for (int i = 0; i < 3; i++) {
            state.update(true, 0.9f, 0.9f, 0f);
        }
        assertEquals(FaceChallengeState.Stage.BLINK_CLOSE, state.getStage());

        for (int i = 0; i < 2; i++) {
            state.update(true, 0.1f, 0.1f, 0f);
        }
        assertEquals(FaceChallengeState.Stage.BLINK_OPEN, state.getStage());

        for (int i = 0; i < 2; i++) {
            state.update(true, 0.9f, 0.9f, 0f);
        }
        assertEquals(FaceChallengeState.Stage.TURN_HEAD, state.getStage());

        for (int i = 0; i < 2; i++) {
            state.update(true, 0.9f, 0.9f, 18f);
        }
        assertEquals(FaceChallengeState.Stage.LOOK_FORWARD, state.getStage());

        for (int i = 0; i < 3; i++) {
            state.update(true, 0.9f, 0.9f, 0f);
        }
        assertEquals(FaceChallengeState.Stage.READY, state.getStage());
        assertTrue(state.isReady());
    }

    @Test
    public void losingFaceResetsChallenge() {
        FaceChallengeState state = new FaceChallengeState();
        for (int i = 0; i < 3; i++) {
            state.update(true, 0.9f, 0.9f, 0f);
        }
        assertEquals(FaceChallengeState.Stage.BLINK_CLOSE, state.getStage());

        state.update(false, null, null, 0f);

        assertEquals(FaceChallengeState.Stage.ALIGN_FACE, state.getStage());
        assertFalse(state.isReady());
    }

    @Test
    public void missingEyeClassificationDoesNotAdvanceBlink() {
        FaceChallengeState state = new FaceChallengeState();
        for (int i = 0; i < 3; i++) {
            state.update(true, null, null, 0f);
        }
        assertEquals(FaceChallengeState.Stage.ALIGN_FACE, state.getStage());
    }

    @Test
    public void smallHeadTurnDoesNotAdvanceChallenge() {
        FaceChallengeState state = new FaceChallengeState();
        for (int i = 0; i < 3; i++) state.update(true, 0.9f, 0.9f, 0f);
        for (int i = 0; i < 2; i++) state.update(true, 0.1f, 0.1f, 0f);
        for (int i = 0; i < 2; i++) state.update(true, 0.9f, 0.9f, 0f);

        state.update(true, 0.9f, 0.9f, 7f);
        state.update(true, 0.9f, 0.9f, 7f);

        assertEquals(FaceChallengeState.Stage.TURN_HEAD, state.getStage());
    }
}

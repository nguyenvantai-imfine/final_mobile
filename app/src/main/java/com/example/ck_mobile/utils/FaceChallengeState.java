package com.example.ck_mobile.utils;

/**
 * Local interaction state machine for a basic camera challenge.
 *
 * This only detects a sequence of visible face/eye/head movements. It is not
 * identity verification, robust liveness detection, or anti-spoof protection.
 */
public final class FaceChallengeState {

    public enum Stage {
        ALIGN_FACE,
        BLINK_CLOSE,
        BLINK_OPEN,
        TURN_HEAD,
        LOOK_FORWARD,
        READY
    }

    private Stage stage = Stage.ALIGN_FACE;
    private int openBaselineFrames;
    private int closedEyeFrames;
    private int reopenedEyeFrames;
    private int turnedHeadFrames;
    private int straightHeadFrames;

    public Stage getStage() {
        return stage;
    }

    public boolean isReady() {
        return stage == Stage.READY;
    }

    public Stage update(boolean faceAligned, Float leftEyeOpenProbability,
                        Float rightEyeOpenProbability, float headYawDegrees) {
        if (!faceAligned) {
            reset();
            return stage;
        }

        boolean eyesKnown = leftEyeOpenProbability != null && rightEyeOpenProbability != null;
        boolean eyesOpen = eyesKnown
                && leftEyeOpenProbability >= 0.70f
                && rightEyeOpenProbability >= 0.70f;
        boolean eyesClosed = eyesKnown
                && leftEyeOpenProbability <= 0.25f
                && rightEyeOpenProbability <= 0.25f;

        switch (stage) {
            case ALIGN_FACE:
                openBaselineFrames = eyesOpen ? openBaselineFrames + 1 : 0;
                if (openBaselineFrames >= 3) {
                    stage = Stage.BLINK_CLOSE;
                    closedEyeFrames = 0;
                }
                break;

            case BLINK_CLOSE:
                closedEyeFrames = eyesClosed ? closedEyeFrames + 1 : 0;
                if (closedEyeFrames >= 2) {
                    stage = Stage.BLINK_OPEN;
                    reopenedEyeFrames = 0;
                }
                break;

            case BLINK_OPEN:
                reopenedEyeFrames = eyesOpen ? reopenedEyeFrames + 1 : 0;
                if (reopenedEyeFrames >= 2) {
                    stage = Stage.TURN_HEAD;
                    turnedHeadFrames = 0;
                }
                break;

            case TURN_HEAD:
                turnedHeadFrames = Math.abs(headYawDegrees) >= 15.0f
                        ? turnedHeadFrames + 1 : 0;
                if (turnedHeadFrames >= 2) {
                    stage = Stage.LOOK_FORWARD;
                    straightHeadFrames = 0;
                }
                break;

            case LOOK_FORWARD:
                straightHeadFrames = Math.abs(headYawDegrees) <= 8.0f
                        ? straightHeadFrames + 1 : 0;
                if (straightHeadFrames >= 3) {
                    stage = Stage.READY;
                }
                break;

            case READY:
                // Keep the completed state until the user explicitly retakes.
                break;
        }
        return stage;
    }

    public void reset() {
        stage = Stage.ALIGN_FACE;
        openBaselineFrames = 0;
        closedEyeFrames = 0;
        reopenedEyeFrames = 0;
        turnedHeadFrames = 0;
        straightHeadFrames = 0;
    }
}

package com.example.ck_mobile.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PasswordStrengthEvaluatorTest {

    @Test
    public void emptyPasswordHasNoStrength() {
        PasswordStrengthEvaluator.Evaluation result =
                PasswordStrengthEvaluator.evaluate("");

        assertEquals(0, result.getScore());
        assertFalse(result.isStrong());
        assertFalse(result.hasMinimumLength());
    }

    @Test
    public void nullPasswordIsHandledSafely() {
        PasswordStrengthEvaluator.Evaluation result =
                PasswordStrengthEvaluator.evaluate(null);

        assertEquals(0, result.getScore());
        assertFalse(result.isStrong());
    }

    @Test
    public void passwordMeetingAllFourChecksIsStrong() {
        PasswordStrengthEvaluator.Evaluation result =
                PasswordStrengthEvaluator.evaluate("Abcdef1!");

        assertEquals(4, result.getScore());
        assertTrue(result.hasMinimumLength());
        assertTrue(result.hasUppercase());
        assertTrue(result.hasLowercase());
        assertTrue(result.hasDigit());
        assertTrue(result.hasSpecialCharacter());
        assertTrue(result.isStrong());
    }

    @Test
    public void strengthScoreIncreasesAsEachMeterRequirementIsSatisfied() {
        assertEquals(1, PasswordStrengthEvaluator.evaluate("abcdefgh").getScore());
        assertEquals(2, PasswordStrengthEvaluator.evaluate("Abcdefgh").getScore());
        assertEquals(3, PasswordStrengthEvaluator.evaluate("Abcdefg1").getScore());
        assertEquals(4, PasswordStrengthEvaluator.evaluate("Abcdef1!").getScore());
    }

    @Test
    public void passwordBelowEightCharactersDoesNotPassLengthCheck() {
        PasswordStrengthEvaluator.Evaluation result =
                PasswordStrengthEvaluator.evaluate("Abcde1!");

        assertFalse(result.hasMinimumLength());
        assertFalse(result.isStrong());
    }

    @Test
    public void missingUppercaseOrLowercaseDoesNotPassMixedCaseCheck() {
        assertFalse(PasswordStrengthEvaluator.evaluate("abcdef1!").isStrong());
        assertFalse(PasswordStrengthEvaluator.evaluate("ABCDEF1!").isStrong());
    }

    @Test
    public void missingDigitDoesNotPassStrengthCheck() {
        PasswordStrengthEvaluator.Evaluation result =
                PasswordStrengthEvaluator.evaluate("Abcdef!!");

        assertFalse(result.hasDigit());
        assertFalse(result.isStrong());
    }

    @Test
    public void missingSpecialCharacterDoesNotPassStrengthCheck() {
        PasswordStrengthEvaluator.Evaluation result =
                PasswordStrengthEvaluator.evaluate("Abcdef12");

        assertFalse(result.hasSpecialCharacter());
        assertFalse(result.isStrong());
    }

    @Test
    public void whitespaceDoesNotCountAsSpecialCharacter() {
        PasswordStrengthEvaluator.Evaluation result =
                PasswordStrengthEvaluator.evaluate("Abcdef1 ");

        assertFalse(result.hasSpecialCharacter());
        assertFalse(result.isStrong());
    }

    @Test
    public void unicodeLettersAreRecognizedByCase() {
        PasswordStrengthEvaluator.Evaluation result =
                PasswordStrengthEvaluator.evaluate("Ábcdef1!");

        assertTrue(result.hasUppercase());
        assertTrue(result.hasLowercase());
        assertTrue(result.isStrong());
    }
}

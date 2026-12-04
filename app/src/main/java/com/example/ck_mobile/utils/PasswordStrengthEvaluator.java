package com.example.ck_mobile.utils;

/**
 * Evaluates the password policy used by the Customer Change Password screen.
 *
 * The four strength-meter checks are: minimum length, mixed letter case,
 * at least one digit, and at least one non-whitespace symbol.
 */
public final class PasswordStrengthEvaluator {
    public static final int MIN_LENGTH = 8;
    public static final int MAX_STRENGTH_SCORE = 4;

    private PasswordStrengthEvaluator() {
        // Utility class.
    }

    public static Evaluation evaluate(String password) {
        String value = password == null ? "" : password;

        boolean hasUppercase = false;
        boolean hasLowercase = false;
        boolean hasDigit = false;
        boolean hasSpecialCharacter = false;

        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);

            if (Character.isUpperCase(codePoint)) {
                hasUppercase = true;
            }
            if (Character.isLowerCase(codePoint)) {
                hasLowercase = true;
            }
            if (Character.isDigit(codePoint)) {
                hasDigit = true;
            }
            if (!Character.isLetterOrDigit(codePoint)
                    && !Character.isWhitespace(codePoint)
                    && !Character.isSpaceChar(codePoint)) {
                hasSpecialCharacter = true;
            }

            offset += Character.charCount(codePoint);
        }

        boolean hasMinimumLength =
                value.codePointCount(0, value.length()) >= MIN_LENGTH;
        boolean hasMixedCase = hasUppercase && hasLowercase;

        int score = 0;
        if (hasMinimumLength) score++;
        if (hasMixedCase) score++;
        if (hasDigit) score++;
        if (hasSpecialCharacter) score++;

        return new Evaluation(
                hasMinimumLength,
                hasUppercase,
                hasLowercase,
                hasDigit,
                hasSpecialCharacter,
                score
        );
    }

    public static final class Evaluation {
        private final boolean minimumLength;
        private final boolean uppercase;
        private final boolean lowercase;
        private final boolean digit;
        private final boolean specialCharacter;
        private final int score;

        private Evaluation(
                boolean minimumLength,
                boolean uppercase,
                boolean lowercase,
                boolean digit,
                boolean specialCharacter,
                int score
        ) {
            this.minimumLength = minimumLength;
            this.uppercase = uppercase;
            this.lowercase = lowercase;
            this.digit = digit;
            this.specialCharacter = specialCharacter;
            this.score = score;
        }

        public boolean hasMinimumLength() {
            return minimumLength;
        }

        public boolean hasUppercase() {
            return uppercase;
        }

        public boolean hasLowercase() {
            return lowercase;
        }

        public boolean hasDigit() {
            return digit;
        }

        public boolean hasSpecialCharacter() {
            return specialCharacter;
        }

        public int getScore() {
            return score;
        }

        public boolean isStrong() {
            return score == MAX_STRENGTH_SCORE;
        }
    }
}

package com.playground.commerce.common.util;

/**
 * The Luhn checksum used by real card networks.
 *
 * <p>Pure, dependency-free, and exhaustively testable — a natural first target for unit
 * tests and for mutation-testing experiments, since almost every mutation of the doubling
 * loop produces an observably wrong answer.
 */
public final class LuhnValidator {

    private LuhnValidator() {
        throw new AssertionError("Utility class must not be instantiated");
    }

    /**
     * @param cardNumber digits only, 13–19 characters
     * @return {@code true} when the number satisfies the Luhn checksum
     */
    public static boolean isValid(String cardNumber) {
        if (cardNumber == null || !cardNumber.matches("\\d{13,19}")) {
            return false;
        }

        int sum = 0;
        boolean doubleDigit = false;

        // Walk right-to-left, doubling every second digit.
        for (int i = cardNumber.length() - 1; i >= 0; i--) {
            int digit = cardNumber.charAt(i) - '0';

            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }

            sum += digit;
            doubleDigit = !doubleDigit;
        }

        return sum % 10 == 0;
    }
}

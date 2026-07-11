package com.playground.commerce.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("LuhnValidator")
class LuhnValidatorTest {

    /** The gateway's documented test cards must all pass, or the simulator is unreachable. */
    @ParameterizedTest(name = "{0} is valid")
    @ValueSource(strings = {
        "4242424242424242", // succeeds at the gateway
        "4000000000000002", // declined by issuer
        "4000000000009995", // insufficient funds
        "4000000000000119", // gateway timeout
        "5555555555554444",
        "4111111111111111"
    })
    @DisplayName("accepts numbers with a correct checksum")
    void acceptsValidNumbers(String cardNumber) {
        assertThat(LuhnValidator.isValid(cardNumber)).isTrue();
    }

    @ParameterizedTest(name = "{0} is invalid")
    @ValueSource(strings = {
        "1234567890123456", // fails the checksum
        "4242424242424243", // last digit off by one
        "4242424242424241"
    })
    @DisplayName("rejects numbers with an incorrect checksum")
    void rejectsBadChecksum(String cardNumber) {
        assertThat(LuhnValidator.isValid(cardNumber)).isFalse();
    }

    @ParameterizedTest(name = "\"{0}\" is invalid")
    @ValueSource(strings = {
        "424242424242", // 12 digits: below the minimum length
        "42424242424242424242", // 20 digits: above the maximum length
        "4242-4242-4242-4242", // separators are not stripped for us
        "4242 4242 4242 4242",
        "abcdefghijklmnop"
    })
    @NullAndEmptySource
    @DisplayName("rejects anything that is not 13 to 19 bare digits")
    void rejectsMalformedInput(String cardNumber) {
        assertThat(LuhnValidator.isValid(cardNumber)).isFalse();
    }

    @Test
    @DisplayName("an all-zero number passes the checksum, so only the length gate rejects it")
    void allZerosAreRejectedByLengthNotChecksum() {
        // Zeros sum to zero, which is divisible by 10, so Luhn alone cannot reject them.
        // 13 zeros is therefore "valid"; 12 is rejected purely on length. Pinning this documents
        // that isValid() is a checksum plus a format check, and never a fraud check.
        assertThat(LuhnValidator.isValid("0000000000000")).isTrue();
        assertThat(LuhnValidator.isValid("000000000000")).isFalse();
    }
}

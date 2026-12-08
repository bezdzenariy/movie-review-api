package com.example.moviereview.practice;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UNIT test (compare with MovieReviewApiIntegrationTest): no Spring context,
 * no database, no Docker — just one class and plain assertions. Fast and isolated.
 */
class PasswordPracticeTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    void samePasswordProducesDifferentHashes_butBothStillMatch() {
        String first = encoder.encode("library-pass");
        String second = encoder.encode("library-pass");

        assertNotEquals(first, second); // fresh random salt on every encode()
        assertTrue(encoder.matches("library-pass", first));
        assertTrue(encoder.matches("library-pass", second));
    }

    @Test
    void wrongOrDifferentlyCasedPasswordDoesNotMatch() {
        String hash = encoder.encode("library-pass");

        assertFalse(encoder.matches("wrong-pass", hash));
        assertFalse(PasswordPractice.canLogin(encoder, "Library-pass", hash)); // case matters
        assertTrue(PasswordPractice.canLogin(encoder, "library-pass", hash));
    }
}

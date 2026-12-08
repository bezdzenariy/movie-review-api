package com.example.moviereview.practice;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Standalone practice exercise from the BCrypt lesson (security module).
 * It is NOT wired into the API in any way — run its main() directly
 * (in IntelliJ: the Run button next to main).
 *
 * PREDICT the output before running:
 *   first.equals(second)                   -> ?
 *   encoder.matches("library-pass", first) -> ?
 *   encoder.matches("wrong-pass", first)   -> ?
 *
 * ANSWERS: false, true, false.
 * BCrypt generates a fresh random salt on every encode() call, so the same
 * password produces different hashes. matches() reads the salt and cost
 * factor back out of the STORED hash and re-hashes the input with them —
 * that is how a one-way hash can still verify a password (no decoding).
 *
 * Dependency note: this project uses lightweight spring-security-crypto,
 * NOT spring-boot-starter-security — the starter would secure every endpoint
 * with a generated login and break the open week-12 demo API.
 */
public class PasswordPractice {

    public static void main(String[] args) {
        // Polymorphism: the reference type is the PasswordEncoder INTERFACE;
        // the concrete implementation (BCrypt) is chosen right here with `new`.
        // In a full Spring app the same choice lives in a @Bean method of a
        // SecurityConfig, and services inject the PasswordEncoder abstraction (DIP).
        PasswordEncoder encoder = new BCryptPasswordEncoder();

        String first = encoder.encode("library-pass");
        String second = encoder.encode("library-pass");

        // Steps 1-2: one password — two different hashes (random salt each time)
        System.out.println("first.equals(second)             = " + first.equals(second));
        System.out.println("matches(\"library-pass\", first)   = " + encoder.matches("library-pass", first));
        System.out.println("matches(\"wrong-pass\", first)     = " + encoder.matches("wrong-pass", first));

        System.out.println("first  = " + first);
        System.out.println("second = " + second);
        // Both start with $2a$10$ (algorithm version + cost factor); the next
        // 22 characters are the random salt — that part differs between runs.

        // Step 3: own check — one capital letter changes everything, because
        // "Library-pass" hashes to a completely different value.
        System.out.println("canLogin(\"library-pass\", second) = " + canLogin(encoder, "library-pass", second));
        System.out.println("canLogin(\"Library-pass\", second) = " + canLogin(encoder, "Library-pass", second));
    }

    /** Step 3 of the exercise: verification extracted into its own method. */
    static boolean canLogin(PasswordEncoder encoder, String input, String storedHash) {
        return encoder.matches(input, storedHash);
    }
}

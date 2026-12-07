package com.bakeflow.auth.infrastructure.security;

import java.security.SecureRandom;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Temporary passwords (ADR-051): four words drawn independently with {@link SecureRandom} from the EFF Large Wordlist
 * (7,772 usable words), joined by hyphens, plus a hyphen and two random digits, for example
 * {@code crumpet-lagoon-velvet-orbit-42}. Entropy log2(7772⁴ × 100) ≈ 58.3 bits; 18–42 ASCII characters.
 *
 * <p>Each candidate must pass the caller's acceptance check (the full password policy for that account); a rejected
 * candidate is regenerated, at most {@value #MAX_ATTEMPTS} times.
 */
public class TemporaryPasswordGenerator {

    public static final int MAX_ATTEMPTS = 10;
    static final int WORDS = 4;

    private final List<String> words;
    private final SecureRandom random;

    public TemporaryPasswordGenerator(List<String> words, SecureRandom random) {
        if (words.isEmpty()) {
            throw new IllegalArgumentException("word list is empty");
        }
        this.words = List.copyOf(words);
        this.random = Objects.requireNonNull(random, "random");
    }

    /** A candidate that {@code acceptable} accepts; never logged by this class. */
    public String generate(Predicate<String> acceptable) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String candidate = candidate();
            if (acceptable.test(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("No acceptable temporary password after " + MAX_ATTEMPTS + " attempts");
    }

    String candidate() {
        StringBuilder password = new StringBuilder();
        for (int i = 0; i < WORDS; i++) {
            password.append(words.get(random.nextInt(words.size()))).append('-');
        }
        int digits = random.nextInt(100);
        return password.append(digits < 10 ? "0" : "").append(digits).toString();
    }

    SecureRandom random() {
        return random;
    }
}

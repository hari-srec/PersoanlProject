package com.bakeflow.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.bakeflow.auth.domain.PasswordPolicy;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** ADR-051 / owner design change 2: SecureRandom, EFF words, ≈ 58 bits, every password passes the full policy. */
class TemporaryPasswordGeneratorTest {

    private static final List<String> CONFIGURED_BLOCKED_WORDS = List.of(
            "bakeflow", "bakery", "bread", "cake", "pastry", "annanagar", "tnagar", "velachery", "admin", "password");
    private static final List<String> ORGANIZATION_WORDS = List.of(
            "Chennai Delights Bakery", "Anna Nagar", "ANN", "T. Nagar", "TNG", "Velachery", "VEL", "Mylapore", "MYL");

    private final TemporaryPasswordGenerator generator =
            new TemporaryPasswordGenerator(EffWordList.load(), new SecureRandom());

    @Test
    void wordListIsTheUnchangedEffLargeListMinusTheFourHyphenatedEntries() {
        List<String> entries = EffWordList.allEntries();
        assertThat(entries).hasSize(EffWordList.PUBLISHED_ENTRIES).doesNotHaveDuplicates();
        assertThat(entries)
                .filteredOn(w -> w.contains("-"))
                .containsExactlyInAnyOrder("drop-down", "felt-tip", "t-shirt", "yo-yo");

        List<String> words = EffWordList.load();
        assertThat(words)
                .hasSize(EffWordList.USABLE_WORDS)
                .doesNotHaveDuplicates()
                .allMatch(w -> w.matches("[a-z]{3,9}"));
        double bits = 4 * (Math.log(words.size()) / Math.log(2)) + Math.log(100) / Math.log(2);
        assertThat(bits).as("entropy in bits").isBetween(58.2, 58.4).isGreaterThan(50);
    }

    @Test
    void thousandGeneratedPasswordsAllPassTheFullPolicyAndAreUnique() {
        PasswordPolicy policy = new PasswordPolicy(12, CommonPasswordList.load(), CONFIGURED_BLOCKED_WORDS);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            String password = generator.candidate(); // raw candidates: no retry hides a failure
            assertThat(password).matches("^([a-z]{3,9}-){4}[0-9]{2}$").hasSizeBetween(18, 42);
            assertThat(password.getBytes(StandardCharsets.UTF_8).length)
                    .isLessThanOrEqualTo(PasswordPolicy.MAX_UTF8_BYTES);
            assertThat(policy.check(password, "priya.an", null, ORGANIZATION_WORDS))
                    .as(password)
                    .isEmpty();
            seen.add(password);
        }
        assertThat(seen).hasSize(1_000);
    }

    @Test
    void regeneratesUntilACandidateIsAccepted() {
        AtomicInteger calls = new AtomicInteger();

        String password = generator.generate(candidate -> calls.incrementAndGet() > 3);

        assertThat(calls.get()).isEqualTo(4);
        assertThat(password).matches("^([a-z]{3,9}-){4}[0-9]{2}$");
    }

    @Test
    void givesUpAfterTenAttempts() {
        AtomicInteger calls = new AtomicInteger();

        assertThatIllegalStateException()
                .isThrownBy(() -> generator.generate(candidate -> {
                    calls.incrementAndGet();
                    return false;
                }));
        assertThat(calls.get()).isEqualTo(TemporaryPasswordGenerator.MAX_ATTEMPTS);
    }

    @Test
    void usesSecureRandomAndTwoDigitSuffixIncludingLeadingZero() {
        assertThat(generator.random()).isExactlyInstanceOf(SecureRandom.class);
        TemporaryPasswordGenerator fixed = new TemporaryPasswordGenerator(List.of("rusk"), new SecureRandom() {
            @Override
            public int nextInt(int bound) {
                return bound == 100 ? 7 : 0;
            }
        });
        assertThat(fixed.candidate()).isEqualTo("rusk-rusk-rusk-rusk-07");
    }
}

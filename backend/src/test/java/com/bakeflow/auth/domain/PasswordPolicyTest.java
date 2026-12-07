package com.bakeflow.auth.domain;

import static com.bakeflow.auth.domain.PasswordPolicyViolation.CONTAINS_USERNAME;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.SAME_AS_CURRENT;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.TOO_COMMON;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.TOO_LONG;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.TOO_MANY_BYTES;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.TOO_SHORT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** ADR-039: 12–64 characters AND at most 72 UTF-8 bytes; common list; username; same as current. */
class PasswordPolicyTest {

    /** Tamil letter "அ" (U+0B85): 1 character, 3 bytes in UTF-8. */
    private static final String TAMIL_A = "அ";

    /** Bread emoji (U+1F35E): 1 character (code point), 2 Java chars, 4 bytes in UTF-8. */
    private static final String BREAD = "🍞";

    private final PasswordPolicy policy = new PasswordPolicy(12, Set.of("password", "unbelievable"));

    @Test
    void acceptsATwelveCharacterPassphrase() {
        assertThat(policy.check("warm buns 6a", "karthik.tn", null)).isEmpty();
    }

    @Test
    void rejectsElevenCharacters() {
        assertThat(policy.check("warm buns 6", "karthik.tn", null)).containsExactly(TOO_SHORT);
    }

    @Test
    void acceptsExactlySixtyFourAsciiCharactersAndRejectsSixtyFive() {
        assertThat(policy.check("b".repeat(64), "karthik.tn", null)).isEmpty();
        assertThat(policy.check("b".repeat(65), "karthik.tn", null)).containsExactly(TOO_LONG);
    }

    @Test
    void tamilTwentyFourLettersIsSeventyTwoBytesAndAccepted() {
        String password = TAMIL_A.repeat(24);
        assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(72);
        assertThat(policy.check(password, "karthik.tn", null)).isEmpty();
    }

    @Test
    void tamilTwentyFiveLettersIsSeventyFiveBytesAndRejectedThoughUnderSixtyFourCharacters() {
        String password = TAMIL_A.repeat(25);
        assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(75);
        assertThat(policy.check(password, "karthik.tn", null)).containsExactly(TOO_MANY_BYTES);
    }

    @Test
    void emojiEighteenIsSeventyTwoBytesAndAcceptedNineteenRejected() {
        assertThat(BREAD.getBytes(StandardCharsets.UTF_8)).hasSize(4);
        assertThat(policy.check(BREAD.repeat(18), "karthik.tn", null)).isEmpty();
        assertThat(policy.check(BREAD.repeat(19), "karthik.tn", null)).containsExactly(TOO_MANY_BYTES);
    }

    @Test
    void mixedTamilAndAsciiAtTheSeventyTwoByteBoundary() {
        String seventyTwo = TAMIL_A.repeat(20) + "abcdefghijkl"; // 60 + 12 bytes
        String seventyThree = seventyTwo + "m";
        assertThat(seventyTwo.getBytes(StandardCharsets.UTF_8)).hasSize(72);
        assertThat(policy.check(seventyTwo, "karthik.tn", null)).isEmpty();
        assertThat(policy.check(seventyThree, "karthik.tn", null)).containsExactly(TOO_MANY_BYTES);
    }

    @Test
    void countsCharactersAsCodePointsNotJavaChars() {
        // 12 emoji = 12 characters (24 Java chars): long enough. 11 emoji = 11 characters: too short.
        assertThat(policy.check(BREAD.repeat(12), "karthik.tn", null)).isEmpty();
        assertThat(policy.check(BREAD.repeat(11), "karthik.tn", null)).containsExactly(TOO_SHORT);
        // 33 emoji = 33 characters (66 Java chars): not "too long", but 132 bytes.
        assertThat(policy.check(BREAD.repeat(33), "karthik.tn", null)).containsExactly(TOO_MANY_BYTES);
    }

    @Test
    void rejectsCommonPasswordsCaseInsensitively() {
        assertThat(policy.check("UnBelievable", "karthik.tn", null)).containsExactly(TOO_COMMON);
    }

    @Test
    void rejectsPasswordContainingTheUsernameCaseInsensitively() {
        assertThat(policy.check("my KARTHIK.TN bakery", "karthik.tn", null)).containsExactly(CONTAINS_USERNAME);
    }

    @Test
    void rejectsSameAsCurrentPassword() {
        assertThat(policy.check("tray of warm buns", "karthik.tn", "tray of warm buns"))
                .containsExactly(SAME_AS_CURRENT);
        assertThat(policy.check("tray of warm buns!", "karthik.tn", "tray of warm buns"))
                .isEmpty();
    }

    @Test
    void allowsSpacesAndAnyScript() {
        assertThat(policy.check("சூடான பன் காலை ஆறு", "karthik.tn", null)).isEmpty();
    }

    @Test
    void reportsSeveralViolationsAtOnceWithMessages() {
        var violations = policy.check("password", "password", null);
        assertThat(violations).containsExactly(TOO_SHORT, TOO_COMMON, CONTAINS_USERNAME);
        assertThat(policy.messages(violations))
                .containsExactly(
                        "must be at least 12 characters",
                        "is too common; choose a longer, less predictable passphrase",
                        "must not contain your username");
        assertThat(TOO_MANY_BYTES.message(12)).startsWith("must be at most 72 bytes in UTF-8");
    }

    @Test
    void minimumLengthIsConfigurableWithinLimits() {
        assertThat(new PasswordPolicy(8, Set.of()).check("abcdefgh", "karthik.tn", null))
                .isEmpty();
        assertThatThrownBy(() -> new PasswordPolicy(7, Set.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PasswordPolicy(65, Set.of())).isInstanceOf(IllegalArgumentException.class);
    }
}

package com.bakeflow.auth.domain;

import static com.bakeflow.auth.domain.PasswordPolicyViolation.BASED_ON_BLOCKED_WORD;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.CONTAINS_USERNAME;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.REPEATED_CHARACTER;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.SAME_AS_CURRENT;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.SIMPLE_SEQUENCE;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.TOO_COMMON;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.TOO_LONG;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.TOO_MANY_BYTES;
import static com.bakeflow.auth.domain.PasswordPolicyViolation.TOO_SHORT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** ADR-039: length and bytes, common list, username, current password, and NIST context-specific checks. */
class PasswordPolicyTest {

    /** The blocked words configured in application.yml. */
    static final List<String> BLOCKED = List.of(
            "bakeflow", "bakery", "bread", "cake", "pastry", "annanagar", "tnagar", "velachery", "admin", "password");

    /** 24 different Tamil letters, 3 bytes each in UTF-8. */
    private static final String TAMIL_24 = "அஆஇஈஉஊஎஏஐஒஓஔகஙசஞடணதநபமயர";

    /** 19 different food emoji, each 1 character (code point), 2 Java chars and 4 bytes in UTF-8. */
    private static final String EMOJI_19 = "🍞🥐🥖🥨🥯🧁🍰🎂🍪🍩🥧🍫🍬🍭🍮🍯🥛🍵🧇";

    private final PasswordPolicy policy = new PasswordPolicy(12, Set.of("password", "unbelievable"), BLOCKED);

    private List<PasswordPolicyViolation> check(String password) {
        return policy.check(password, "karthik.tn", null);
    }

    private static String emoji(int count) {
        StringBuilder sb = new StringBuilder();
        int[] cps = EMOJI_19.codePoints().toArray();
        for (int i = 0; i < count; i++) {
            sb.appendCodePoint(cps[i % cps.length]);
        }
        return sb.toString();
    }

    @Nested
    class LengthAndBytes {

        @Test
        void acceptsATwelveCharacterPassphraseAndRejectsEleven() {
            assertThat(check("warm buns 6a")).isEmpty();
            assertThat(check("warm buns 6")).containsExactly(TOO_SHORT);
        }

        @Test
        void acceptsExactlySixtyFourAsciiCharactersAndRejectsSixtyFive() {
            String base = "tray of buns ".repeat(6);
            assertThat(check(base.substring(0, 64))).isEmpty();
            assertThat(check(base.substring(0, 65))).containsExactly(TOO_LONG);
        }

        @Test
        void tamilTwentyFourLettersIsSeventyTwoBytesAndAccepted() {
            assertThat(TAMIL_24.getBytes(StandardCharsets.UTF_8)).hasSize(72);
            assertThat(check(TAMIL_24)).isEmpty();
        }

        @Test
        void tamilTwentyFiveLettersIsSeventyFiveBytesAndRejectedThoughUnderSixtyFourCharacters() {
            String password = TAMIL_24 + "ல";
            assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(75);
            assertThat(password.codePointCount(0, password.length())).isEqualTo(25);
            assertThat(check(password)).containsExactly(TOO_MANY_BYTES);
        }

        @Test
        void emojiEighteenIsSeventyTwoBytesAndAcceptedNineteenRejected() {
            assertThat(emoji(18).getBytes(StandardCharsets.UTF_8)).hasSize(72);
            assertThat(check(emoji(18))).isEmpty();
            assertThat(check(emoji(19))).containsExactly(TOO_MANY_BYTES);
        }

        @Test
        void mixedTamilAndAsciiAtTheSeventyTwoByteBoundary() {
            String seventyTwo = TAMIL_24.substring(0, 20) + "plum jam tea"; // 60 + 12 bytes
            String seventyThree = seventyTwo + "s";
            assertThat(seventyTwo.getBytes(StandardCharsets.UTF_8)).hasSize(72);
            assertThat(check(seventyTwo)).isEmpty();
            assertThat(check(seventyThree)).containsExactly(TOO_MANY_BYTES);
        }

        @Test
        void countsCharactersAsCodePointsNotJavaChars() {
            assertThat(check(emoji(12))).isEmpty(); // 12 characters, 24 Java chars
            assertThat(check(emoji(11))).containsExactly(TOO_SHORT);
            assertThat(check(emoji(33))).containsExactly(TOO_MANY_BYTES); // 33 characters, 132 bytes
        }

        @Test
        void allowsSpacesAndAnyScript() {
            assertThat(check("சூடான பன் காலை ஆறு")).isEmpty();
        }
    }

    @Nested
    class ListsAndAccount {

        @Test
        void rejectsCommonPasswordsCaseInsensitively() {
            assertThat(check("UnBelievable")).containsExactly(TOO_COMMON);
        }

        @Test
        void rejectsPasswordContainingTheUsernameCaseInsensitively() {
            assertThat(check("my KARTHIK.TN bakery")).containsExactly(CONTAINS_USERNAME);
        }

        @Test
        void rejectsSameAsCurrentPassword() {
            assertThat(policy.check("tray of warm buns", "karthik.tn", "tray of warm buns"))
                    .containsExactly(SAME_AS_CURRENT);
            assertThat(policy.check("tray of warm buns!", "karthik.tn", "tray of warm buns"))
                    .isEmpty();
        }
    }

    @Nested
    class BlockedWords {

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "Bakery@2026!!", // the owner's example
                    "bakeflow12345", // the owner's example
                    "MyBakery2026!", // only two own letters besides the blocked word
                    "AnnaNagar#2026",
                    "Velachery_001",
                    "breadbread1234", // the same blocked word twice
                    "B@k3ry2026!!", // common substitutions @->a, 3->e
                    "P@ssw0rd#2026",
                    "ADMIN-2026-ok!"
                })
        void rejectsPasswordsThatAreMostlyABlockedWord(String password) {
            assertThat(check(password)).contains(BASED_ON_BLOCKED_WORD);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "warm bread at dawn", // the dev default must stay valid
                    "chocolate cake for priya",
                    "tnagar morning rush 2026",
                    "my favourite pastry is puff"
                })
        void acceptsLongPassphrasesThatMerelyContainABlockedWord(String password) {
            assertThat(check(password)).isEmpty();
        }

        @Test
        void blockedWordsAreConfigurable() {
            PasswordPolicy withoutBlockedWords = new PasswordPolicy(12, Set.of(), List.of());
            assertThat(withoutBlockedWords.check("Bakery@2026!!", "karthik.tn", null))
                    .isEmpty();
            PasswordPolicy branchWords = new PasswordPolicy(12, Set.of(), List.of("Mylapore"));
            assertThat(branchWords.check("MYLAPORE#2026!", "karthik.tn", null)).containsExactly(BASED_ON_BLOCKED_WORD);
        }
    }

    @Nested
    class RepetitionAndSequences {

        @ParameterizedTest
        @ValueSource(strings = {"aaaaaaaaaaaa", "############", "            ", "ஆஆஆஆஆஆஆஆஆஆஆஆ"})
        void rejectsOneRepeatedCharacter(String password) {
            assertThat(check(password)).containsExactly(REPEATED_CHARACTER);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "123456789012", // ascending digits, wrapping 9 -> 0
                    "210987654321", // descending digits
                    "abcdefghijkl", // alphabet
                    "ABCDEFGHIJKL", // case-insensitive
                    "zyxwvutsrqpo", // alphabet backwards
                    "qwertyuiopas", // keyboard rows
                    "lkjhgfdsapoi" // keyboard backwards
                })
        void rejectsSimpleSequences(String password) {
            assertThat(check(password)).containsExactly(SIMPLE_SEQUENCE);
        }

        @Test
        void acceptsDigitsAndLettersThatAreNotASequence() {
            assertThat(check("1357924680ab")).isEmpty();
            assertThat(check("qwerty and tea")).isEmpty();
        }
    }

    @Test
    void reportsSeveralViolationsAtOnceWithMessages() {
        var violations = policy.check("password", "password", null);
        assertThat(violations).containsExactly(TOO_SHORT, TOO_COMMON, CONTAINS_USERNAME, BASED_ON_BLOCKED_WORD);
        assertThat(policy.messages(violations))
                .startsWith(
                        "must be at least 12 characters",
                        "is too common; choose a longer, less predictable passphrase",
                        "must not contain your username");
        assertThat(TOO_MANY_BYTES.message(12)).startsWith("must be at most 72 bytes in UTF-8");
        assertThat(SIMPLE_SEQUENCE.message(12)).contains("qwerty");
    }

    @Test
    void minimumLengthIsConfigurableWithinLimits() {
        assertThat(new PasswordPolicy(8, Set.of(), List.of()).check("plum jam", "karthik.tn", null))
                .isEmpty();
        assertThatThrownBy(() -> new PasswordPolicy(7, Set.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PasswordPolicy(65, Set.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

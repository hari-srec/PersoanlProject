package com.bakeflow.auth.domain;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Staff password rules (ADR-039, OQ-30): 12–64 characters <b>and</b> at most 72 bytes in UTF-8 (BCrypt only uses
 * the first 72 bytes, so longer input is rejected rather than silently truncated); not a common password; does not
 * contain the username; differs from the current password. No composition rules.
 *
 * <p>Context-specific checks (NIST SP 800-63B): not mostly a blocked word (bakery, branch names, …) padded with
 * digits or symbols; not one repeated character; not a simple sequence (digits, alphabet, keyboard rows). A long
 * passphrase that merely <i>contains</i> a blocked word ("warm bread at dawn") is fine.
 *
 * <p>Characters are counted as Unicode code points, so an emoji counts as one character even though Java stores it
 * as two {@code char}s.
 */
public final class PasswordPolicy {

    public static final int MAX_CHARACTERS = 64;
    public static final int MAX_UTF8_BYTES = 72;
    private static final int MIN_USERNAME_LENGTH_TO_CHECK = 3;

    /**
     * After removing every blocked word from the letters of a password, fewer than this many letters left means the
     * password is "mostly a blocked word" ("Bakery@2026!!" → "", "MyBakery2026" → "my").
     */
    static final int MIN_OWN_LETTERS_BESIDES_BLOCKED_WORDS = 4;

    /** Bases for the sequence check; each is also checked reversed and wrapped around ("…7890123…"). */
    private static final List<String> SEQUENCES =
            List.of("0123456789", "abcdefghijklmnopqrstuvwxyz", "qwertyuiopasdfghjklzxcvbnm");

    private static final Map<Character, Character> LEET =
            Map.of('@', 'a', '4', 'a', '3', 'e', '1', 'i', '!', 'i', '0', 'o', '$', 's', '5', 's', '7', 't');

    private final int minLength;
    private final Set<String> commonPasswordsLowerCase;
    private final List<String> blockedWordsLowerCase;

    /**
     * @param minLength minimum number of characters (configurable, 8–64)
     * @param commonPasswordsLowerCase common passwords, already lower case
     * @param blockedWords context-specific words (configuration; module 3.2 adds branch names)
     */
    public PasswordPolicy(int minLength, Set<String> commonPasswordsLowerCase, Collection<String> blockedWords) {
        if (minLength < 8 || minLength > MAX_CHARACTERS) {
            throw new IllegalArgumentException("minLength must be between 8 and " + MAX_CHARACTERS);
        }
        this.minLength = minLength;
        this.commonPasswordsLowerCase = Set.copyOf(commonPasswordsLowerCase);
        this.blockedWordsLowerCase = normaliseBlockedWords(blockedWords);
    }

    /** Letters only, lower case, distinct, longest first (so "bakeflow" is removed before a word it contains). */
    private static List<String> normaliseBlockedWords(Collection<String> blockedWords) {
        return blockedWords.stream()
                .map(w -> lettersOnly(w.toLowerCase(Locale.ROOT)))
                .filter(w -> !w.isEmpty())
                .distinct()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();
    }

    /** As {@link #check(String, String, String, Collection)} with the configured blocked words only. */
    public List<PasswordPolicyViolation> check(String password, String username, @Nullable String currentPassword) {
        return check(password, username, currentPassword, List.of());
    }

    /**
     * Checks a new password. Returns every broken rule (empty list = acceptable).
     *
     * @param username the account's username (rule: must not be contained, case-insensitive)
     * @param currentPassword the current plain-text password when known (password change), otherwise {@code null}
     * @param contextBlockedWords words of the account's context read per check (branch names and codes, organization
     *     name; ADR-050), in addition to the configured ones
     */
    public List<PasswordPolicyViolation> check(
            String password,
            String username,
            @Nullable String currentPassword,
            Collection<String> contextBlockedWords) {
        Objects.requireNonNull(password, "password");
        List<String> blockedWords = contextBlockedWords.isEmpty()
                ? blockedWordsLowerCase
                : normaliseBlockedWords(
                        java.util.stream.Stream.concat(blockedWordsLowerCase.stream(), contextBlockedWords.stream())
                                .toList());
        List<PasswordPolicyViolation> violations = new ArrayList<>();

        int characters = password.codePointCount(0, password.length());
        if (characters < minLength) {
            violations.add(PasswordPolicyViolation.TOO_SHORT);
        }
        if (characters > MAX_CHARACTERS) {
            violations.add(PasswordPolicyViolation.TOO_LONG);
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES) {
            violations.add(PasswordPolicyViolation.TOO_MANY_BYTES);
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (commonPasswordsLowerCase.contains(lower)) {
            violations.add(PasswordPolicyViolation.TOO_COMMON);
        }
        String normalisedUsername = username.trim().toLowerCase(Locale.ROOT);
        if (normalisedUsername.length() >= MIN_USERNAME_LENGTH_TO_CHECK && lower.contains(normalisedUsername)) {
            violations.add(PasswordPolicyViolation.CONTAINS_USERNAME);
        }
        if (isMostlyBlockedWord(lower, blockedWords)) {
            violations.add(PasswordPolicyViolation.BASED_ON_BLOCKED_WORD);
        }
        boolean repeated = isOneRepeatedCharacter(password);
        if (repeated) {
            violations.add(PasswordPolicyViolation.REPEATED_CHARACTER);
        }
        if (!repeated && isSimpleSequence(lower)) {
            violations.add(PasswordPolicyViolation.SIMPLE_SEQUENCE);
        }
        if (password.equals(currentPassword)) {
            violations.add(PasswordPolicyViolation.SAME_AS_CURRENT);
        }
        return List.copyOf(violations);
    }

    /**
     * True when the password, reduced to its letters (directly and after undoing common substitutions such as
     * {@code @→a}, {@code 0→o}), consists of blocked words plus fewer than four other letters.
     */
    private static boolean isMostlyBlockedWord(String lower, List<String> blockedWords) {
        return isMostlyBlocked(lettersOnly(lower), blockedWords)
                || isMostlyBlocked(lettersOnly(undoLeet(lower)), blockedWords);
    }

    private static boolean isMostlyBlocked(String letters, List<String> blockedWords) {
        String remaining = letters;
        boolean found = false;
        for (String word : blockedWords) {
            if (remaining.contains(word)) {
                found = true;
                remaining = remaining.replace(word, "");
            }
        }
        return found && remaining.length() < MIN_OWN_LETTERS_BESIDES_BLOCKED_WORDS;
    }

    private static boolean isOneRepeatedCharacter(String password) {
        return password.codePoints().distinct().count() == 1;
    }

    /** The whole password is a run of consecutive characters of a base sequence, forwards or backwards. */
    private static boolean isSimpleSequence(String lower) {
        for (String base : SEQUENCES) {
            String forward = base.repeat(lower.length() / base.length() + 2);
            String backward = new StringBuilder(forward).reverse().toString();
            if (forward.contains(lower) || backward.contains(lower)) {
                return true;
            }
        }
        return false;
    }

    private static String lettersOnly(String text) {
        StringBuilder letters = new StringBuilder(text.length());
        text.codePoints().filter(Character::isLetter).forEach(letters::appendCodePoint);
        return letters.toString();
    }

    private static String undoLeet(String lower) {
        StringBuilder out = new StringBuilder(lower.length());
        for (char c : lower.toCharArray()) {
            out.append(LEET.getOrDefault(c, c));
        }
        return out.toString();
    }

    public List<String> messages(List<PasswordPolicyViolation> violations) {
        return violations.stream().map(v -> v.message(minLength)).toList();
    }

    public int minLength() {
        return minLength;
    }
}

package com.bakeflow.auth.domain;

/** One broken password rule (ADR-039). Messages are returned as field errors on {@code newPassword}. */
public enum PasswordPolicyViolation {
    TOO_SHORT("must be at least %d characters"),
    TOO_LONG("must be at most " + PasswordPolicy.MAX_CHARACTERS + " characters"),
    TOO_MANY_BYTES("must be at most " + PasswordPolicy.MAX_UTF8_BYTES
            + " bytes in UTF-8 (Tamil letters and emoji take 3–4 bytes each)"),
    TOO_COMMON("is too common; choose a longer, less predictable passphrase"),
    CONTAINS_USERNAME("must not contain your username"),
    BASED_ON_BLOCKED_WORD("is mostly an easy-to-guess word (such as the bakery's or a branch's name) with digits or"
            + " symbols; use a passphrase of several words instead"),
    REPEATED_CHARACTER("must not be one character repeated"),
    SIMPLE_SEQUENCE("must not be a simple sequence such as 123456…, abcdef… or qwerty…"),
    SAME_AS_CURRENT("must be different from your current password");

    private final String messageTemplate;

    PasswordPolicyViolation(String messageTemplate) {
        this.messageTemplate = messageTemplate;
    }

    /** User-facing message; {@code minLength} fills the TOO_SHORT template. */
    public String message(int minLength) {
        return messageTemplate.contains("%d") ? String.format(messageTemplate, minLength) : messageTemplate;
    }
}

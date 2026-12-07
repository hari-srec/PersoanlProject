package com.bakeflow.auth;

import java.util.Collection;

/**
 * Service-provider interface (ADR-050): context-specific words a staff member's password must not be based on, read
 * on every password check so new branches count immediately. The organization module contributes branch names and
 * codes and the organization's display name. Called inside auth's transaction.
 */
public interface PasswordBlockedWordsProvider {

    /** Words for staff of this organization (any case and spacing; the policy keeps letters only). */
    Collection<String> blockedWords(long organizationId);
}

package com.bakeflow.organization.api.dto;

/** Patterns shared by request records; they match the domain rules, so valid requests never fail in the domain. */
final class ValidationPatterns {

    static final String E164 = "^\\+[1-9][0-9]{7,14}$";
    static final String E164_MESSAGE = "must be in E.164 format, for example +914423456789";
    static final String EMAIL = "^\\s*[^@\\s]+@[^@\\s]+\\.[^@\\s]+\\s*$";
    static final String EMAIL_MESSAGE = "must be a valid email address";
    static final String ROLE = "^(SUPER_ADMIN|ORG_ADMIN|BRANCH_MANAGER|BRANCH_STAFF)$";
    static final String ROLE_MESSAGE = "must be SUPER_ADMIN, ORG_ADMIN, BRANCH_MANAGER or BRANCH_STAFF";

    private ValidationPatterns() {}
}

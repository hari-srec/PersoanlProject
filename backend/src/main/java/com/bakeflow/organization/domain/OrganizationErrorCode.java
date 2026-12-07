package com.bakeflow.organization.domain;

import com.bakeflow.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Error codes of the organization module (organization-api.md §7). Codes are {@code "ORGANIZATION_" + name()}. */
public enum OrganizationErrorCode implements ErrorCode {
    GSTIN_TAKEN(HttpStatus.CONFLICT, "GSTIN already registered"),
    INACTIVE(HttpStatus.FORBIDDEN, "Organization inactive"),
    BRANCH_CODE_TAKEN(HttpStatus.CONFLICT, "Branch code already used"),
    BRANCH_NAME_TAKEN(HttpStatus.CONFLICT, "Branch name already used"),
    BRANCH_ACCESS_DENIED(HttpStatus.FORBIDDEN, "Branch access denied"),
    BRANCH_INACTIVE(HttpStatus.CONFLICT, "Branch inactive"),
    STAFF_USERNAME_TAKEN(HttpStatus.CONFLICT, "Username already taken"),
    STAFF_MANAGEMENT_DENIED(HttpStatus.FORBIDDEN, "Staff management denied"),
    SELF_MANAGEMENT_DENIED(HttpStatus.UNPROCESSABLE_CONTENT, "Self-management denied"),
    LAST_ORG_ADMIN(HttpStatus.UNPROCESSABLE_CONTENT, "Last organization administrator"),
    INVALID_BRANCH_ASSIGNMENT(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid branch assignment");

    private final HttpStatus status;
    private final String title;

    OrganizationErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    @Override
    public String code() {
        return "ORGANIZATION_" + name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String title() {
        return title;
    }
}

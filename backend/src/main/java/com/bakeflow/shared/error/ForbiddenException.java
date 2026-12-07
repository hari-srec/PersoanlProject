package com.bakeflow.shared.error;

import org.springframework.http.HttpStatus;

/**
 * The caller is signed in and holds the permission, but a scope rule forbids this action (for example
 * {@code ORGANIZATION_INACTIVE}, {@code ORGANIZATION_BRANCH_ACCESS_DENIED}). The module's {@link ErrorCode} must map
 * to 403. Missing permissions are handled by method security ({@code SHARED_FORBIDDEN}).
 */
public class ForbiddenException extends BakeFlowException {

    public ForbiddenException(ErrorCode errorCode, String detail) {
        super(requireForbidden(errorCode), detail);
    }

    private static ErrorCode requireForbidden(ErrorCode errorCode) {
        if (errorCode.status() != HttpStatus.FORBIDDEN) {
            throw new IllegalArgumentException("ForbiddenException needs a 403 error code but got " + errorCode.status()
                    + " for " + errorCode.code());
        }
        return errorCode;
    }
}

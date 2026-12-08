package com.bakeflow.shared.error;

import org.springframework.http.HttpStatus;

/**
 * A request rejected because of its content, not a field rule: for example an upload that is not a real image
 * ({@code 400}) or too large ({@code 413}). The {@link ErrorCode} must map to 400 or 413.
 */
public class InvalidRequestException extends BakeFlowException {

    public InvalidRequestException(ErrorCode errorCode, String detail) {
        super(requireClientError(errorCode), detail);
    }

    private static ErrorCode requireClientError(ErrorCode errorCode) {
        HttpStatus status = errorCode.status();
        if (status != HttpStatus.BAD_REQUEST && status != HttpStatus.CONTENT_TOO_LARGE) {
            throw new IllegalArgumentException("InvalidRequestException needs a 400 or 413 code, got " + status);
        }
        return errorCode;
    }
}

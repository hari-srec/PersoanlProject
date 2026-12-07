package com.bakeflow.shared.error;

import java.util.List;

/**
 * Field validation that Bean Validation on the request cannot express (cross-field rules, check digits). Same
 * response as annotation failures: {@code 400 SHARED_VALIDATION_FAILED} with an {@code errors} list.
 */
public class ValidationException extends BakeFlowException {

    public ValidationException(List<FieldErrorItem> fieldErrors) {
        super(SharedErrorCode.VALIDATION_FAILED, GlobalExceptionHandler.VALIDATION_DETAIL, fieldErrors);
        if (fieldErrors.isEmpty()) {
            throw new IllegalArgumentException("at least one field error is required");
        }
    }

    public static ValidationException of(String field, String message) {
        return new ValidationException(List.of(new FieldErrorItem(field, message)));
    }
}

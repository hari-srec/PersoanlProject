package com.bakeflow.auth.domain;

import com.bakeflow.shared.error.BakeFlowException;
import com.bakeflow.shared.error.FieldErrorItem;
import java.util.List;

/** {@code 400 AUTH_PASSWORD_POLICY_VIOLATION} with one {@code errors} entry per broken rule (auth-api.md §8). */
public class PasswordPolicyException extends BakeFlowException {

    public PasswordPolicyException(String field, List<String> messages) {
        super(
                AuthErrorCode.PASSWORD_POLICY_VIOLATION,
                "The new password does not meet the password rules.",
                messages.stream().map(m -> new FieldErrorItem(field, m)).toList());
    }
}

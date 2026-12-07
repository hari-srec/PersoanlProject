package com.bakeflow.shared.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class SharedExceptionsTest {

    @Test
    void staleVersionPassesOnlyForTheCurrentVersion() {
        assertThatNoException().isThrownBy(() -> StaleVersionException.requireVersion(3, 3));
        assertThatThrownBy(() -> StaleVersionException.requireVersion(3, 2))
                .isInstanceOf(StaleVersionException.class)
                .hasMessage(StaleVersionException.DETAIL)
                .extracting(e -> ((BakeFlowException) e).getErrorCode())
                .isEqualTo(SharedErrorCode.CONFLICT);
    }

    @Test
    void validationExceptionNeedsAtLeastOneFieldError() {
        assertThat(ValidationException.of("sort", "bad").getFieldErrors())
                .containsExactly(new FieldErrorItem("sort", "bad"));
        assertThatIllegalArgumentException().isThrownBy(() -> new ValidationException(List.of()));
    }

    @Test
    void forbiddenExceptionAcceptsOnly403Codes() {
        assertThat(new ForbiddenException(SharedErrorCode.FORBIDDEN, "no").getErrorCode())
                .isEqualTo(SharedErrorCode.FORBIDDEN);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ForbiddenException(SharedErrorCode.CONFLICT, "no"))
                .withMessageContaining("403");
    }
}

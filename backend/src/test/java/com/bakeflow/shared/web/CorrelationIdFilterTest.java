package com.bakeflow.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CorrelationIdFilterTest {

    @Test
    void reusesSafeIncomingId() {
        assertThat(CorrelationIdFilter.resolve("abc-123_DEF.456")).isEqualTo("abc-123_DEF.456");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short", "has space inside", "line\nbreak-injection", "<script>alert</script>"})
    void generatesUuidForMissingOrUnsafeId(String incoming) {
        String resolved = CorrelationIdFilter.resolve(incoming);
        assertThat(UUID.fromString(resolved)).isNotNull();
    }

    @Test
    void rejectsIdLongerThan64Characters() {
        String tooLong = "a".repeat(65);
        assertThat(CorrelationIdFilter.resolve(tooLong)).isNotEqualTo(tooLong);
    }
}

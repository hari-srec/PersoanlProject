package com.bakeflow.organization.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class AuditChangeTest {

    private static Map<String, @Nullable Object> map(Object... keyValues) {
        Map<String, @Nullable Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    @Test
    void keepsOnlyChangedFieldsIncludingNullTransitions() {
        Map<String, @Nullable Object> before = map("name", "A", "city", "Chennai", "percent", null);
        Map<String, @Nullable Object> after = map("name", "B", "city", "Chennai", "percent", "50.00");

        AuditChange change = AuditChange.between(before, after);

        assertThat(change.before()).containsOnlyKeys("name", "percent").containsEntry("name", "A");
        assertThat(change.before().get("percent")).isNull();
        assertThat(change.after()).containsExactly(Map.entry("name", "B"), Map.entry("percent", "50.00"));
        assertThat(change.isEmpty()).isFalse();
    }

    @Test
    void identicalSnapshotsAreEmpty() {
        assertThat(AuditChange.between(map("a", 1), map("a", 1)).isEmpty()).isTrue();
    }
}

package com.bakeflow.audit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Before/after audit snapshots reduced to the fields that changed ("snapshot only the fields needed to explain the
 * change", CLAUDE.md). Snapshots are built from explicit field lists, never from whole entities, so no secret can
 * slip in.
 */
public record AuditChange(Map<String, @Nullable Object> before, Map<String, @Nullable Object> after) {

    public static AuditChange between(Map<String, @Nullable Object> before, Map<String, @Nullable Object> after) {
        Map<String, @Nullable Object> changedBefore = new LinkedHashMap<>();
        Map<String, @Nullable Object> changedAfter = new LinkedHashMap<>();
        for (Map.Entry<String, @Nullable Object> entry : after.entrySet()) {
            Object old = before.get(entry.getKey());
            if (!Objects.equals(old, entry.getValue())) {
                changedBefore.put(entry.getKey(), old);
                changedAfter.put(entry.getKey(), entry.getValue());
            }
        }
        return new AuditChange(changedBefore, changedAfter);
    }

    public boolean isEmpty() {
        return after.isEmpty();
    }
}

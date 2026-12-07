package com.bakeflow.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.shared.security.CurrentActor;
import org.junit.jupiter.api.Test;

class AuditEntryRequestTest {

    @Test
    void buildsEntryFluently() {
        AuditEntryRequest entry = AuditEntryRequest.of("STOCK_ADJUSTMENT_APPROVED", "STOCK_ADJUSTMENT", 15L)
                .withScope(1L, 3L)
                .withChange("before", "after")
                .withSummary("Approved");

        assertThat(entry.entityId()).isEqualTo("15");
        assertThat(entry.organizationId()).isEqualTo(1L);
        assertThat(entry.branchId()).isEqualTo(3L);
        assertThat(entry.summary()).isEqualTo("Approved");
    }

    @Test
    void rejectsActionsThatAreNotUpperSnakeCase() {
        assertThatThrownBy(() -> AuditEntryRequest.of("stockApproved", "STOCK", 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("action");
        assertThatThrownBy(() -> AuditEntryRequest.of("OK", "stock adjustment", 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entityType");
    }

    @Test
    void rejectsOverlongSummary() {
        AuditEntryRequest entry = AuditEntryRequest.of("A", "B", 1);
        assertThatThrownBy(() -> entry.withSummary("x".repeat(501))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void actorIsNullUnlessSetExplicitly() {
        AuditEntryRequest entry = AuditEntryRequest.of("LOGIN_FAILED", "STAFF_USER", 12L);
        assertThat(entry.actor()).isNull();

        AuditEntryRequest anonymous = entry.withActor(CurrentActor.ANONYMOUS).withSummary("Wrong password");
        assertThat(anonymous.actor()).isEqualTo(CurrentActor.ANONYMOUS);
        assertThat(anonymous.summary()).isEqualTo("Wrong password");

        AuditEntryRequest staff = entry.withActor(CurrentActor.staff(12, "BRANCH_STAFF"));
        assertThat(staff.actor()).isNotNull();
        assertThat(staff.actor().key()).isEqualTo("STAFF:12");
        assertThat(staff.actor().role()).isEqualTo("BRANCH_STAFF");
    }
}

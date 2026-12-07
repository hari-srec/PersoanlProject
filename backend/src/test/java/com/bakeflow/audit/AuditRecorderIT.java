package com.bakeflow.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.audit.domain.AuditLogEntry;
import com.bakeflow.audit.infrastructure.persistence.AuditLogRepository;
import com.bakeflow.shared.security.CurrentActor;
import com.bakeflow.support.IntegrationTest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** BR-15: audit entries are written in the caller's transaction and can be read back. */
@IntegrationTest
class AuditRecorderIT {

    record QuantitySnapshot(String status, int quantity) {}

    @Autowired
    AuditRecorder auditRecorder;

    @Autowired
    AuditLogRepository repository;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JsonMapper jsonMapper;

    @Test
    void writesEntryInsideTransactionAndReadsItBack() {
        String entityId = uniqueId();
        Instant before = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        tx.executeWithoutResult(status ->
                auditRecorder.record(AuditEntryRequest.of("STOCK_ADJUSTMENT_APPROVED", "STOCK_ADJUSTMENT", entityId)
                        .withScope(1L, 3L)
                        .withChange(new QuantitySnapshot("PENDING", -6), new QuantitySnapshot("APPROVED", -6))
                        .withSummary("Approved adjustment of -6 units")));

        List<AuditLogEntry> entries = repository.findByEntityTypeAndEntityIdOrderByIdAsc("STOCK_ADJUSTMENT", entityId);
        assertThat(entries).hasSize(1);
        AuditLogEntry entry = entries.getFirst();
        assertThat(entry.getAction()).isEqualTo("STOCK_ADJUSTMENT_APPROVED");
        assertThat(entry.getOrganizationId()).isEqualTo(1L);
        assertThat(entry.getBranchId()).isEqualTo(3L);
        assertThat(entry.getSummary()).isEqualTo("Approved adjustment of -6 units");
        assertThat(entry.getCreatedBy()).isEqualTo("SYSTEM");
        assertThat(entry.getActorRole()).isNull();
        assertThat(entry.getCreatedAt()).isAfterOrEqualTo(before);

        JsonNode beforeJson = jsonMapper.readTree(entry.getBeforeState());
        JsonNode afterJson = jsonMapper.readTree(entry.getAfterState());
        assertThat(beforeJson.get("status").asString()).isEqualTo("PENDING");
        assertThat(afterJson.get("status").asString()).isEqualTo("APPROVED");
        assertThat(afterJson.get("quantity").asInt()).isEqualTo(-6);
    }

    @Test
    void explicitActorOverridesTheCurrentActorAndStoresTheRole() {
        String staffEntityId = uniqueId();
        String anonymousEntityId = uniqueId();

        tx.executeWithoutResult(status -> {
            auditRecorder.record(AuditEntryRequest.of("LOGIN_SUCCEEDED", "STAFF_USER", staffEntityId)
                    .withActor(CurrentActor.staff(7, "BRANCH_MANAGER")));
            auditRecorder.record(AuditEntryRequest.of("LOGIN_FAILED", "STAFF_USER", anonymousEntityId)
                    .withActor(CurrentActor.ANONYMOUS)
                    .withSummary("Wrong password"));
        });

        AuditLogEntry staff = repository
                .findByEntityTypeAndEntityIdOrderByIdAsc("STAFF_USER", staffEntityId)
                .getFirst();
        assertThat(staff.getCreatedBy()).isEqualTo("STAFF:7");
        assertThat(staff.getActorRole()).isEqualTo("BRANCH_MANAGER");

        AuditLogEntry anonymous = repository
                .findByEntityTypeAndEntityIdOrderByIdAsc("STAFF_USER", anonymousEntityId)
                .getFirst();
        assertThat(anonymous.getCreatedBy()).isEqualTo("ANONYMOUS");
        assertThat(anonymous.getActorRole()).isNull();
    }

    @Test
    void rolledBackBusinessChangeAlsoRemovesTheAuditEntry() {
        String entityId = uniqueId();

        tx.executeWithoutResult(status -> {
            auditRecorder.record(AuditEntryRequest.of("STOCK_ADJUSTMENT_APPROVED", "STOCK_ADJUSTMENT", entityId));
            status.setRollbackOnly(); // simulates a later failure in the business method
        });

        assertThat(repository.findByEntityTypeAndEntityIdOrderByIdAsc("STOCK_ADJUSTMENT", entityId))
                .isEmpty();
    }

    @Test
    void refusesToRecordWithoutTransaction() {
        assertThatThrownBy(() -> auditRecorder.record(AuditEntryRequest.of("X_DONE", "X", 1)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private static String uniqueId() {
        return UUID.randomUUID().toString();
    }
}

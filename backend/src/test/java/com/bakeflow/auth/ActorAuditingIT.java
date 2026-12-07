package com.bakeflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.audit.domain.AuditLogEntry;
import com.bakeflow.audit.infrastructure.persistence.AuditLogRepository;
import com.bakeflow.auth.infrastructure.security.StaffAuthenticationToken;
import com.bakeflow.shared.domain.TestWidget;
import com.bakeflow.shared.domain.TestWidgetRepository;
import com.bakeflow.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;

/** TD-03 / TD-12: the authenticated staff user is the actor for JPA auditing and the audit log, with the role. */
@IntegrationTest
class ActorAuditingIT {

    @Autowired
    TestWidgetRepository widgets;

    @Autowired
    AuditRecorder auditRecorder;

    @Autowired
    AuditLogRepository auditLog;

    @Autowired
    TransactionTemplate tx;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void signIn(long staffId, String role) {
        Jwt jwt = Jwt.withTokenValue("t")
                .header("alg", "HS256")
                .subject(Long.toString(staffId))
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new StaffAuthenticationToken(
                        new AuthenticatedStaff(staffId, 1L, role, 99, false), jwt, List.of()));
    }

    @Test
    void authenticatedStaffIsRecordedAsCreatorAndAuditActorWithRole() {
        signIn(42, "BRANCH_MANAGER");
        String entityId = UUID.randomUUID().toString();

        TestWidget saved = widgets.save(new TestWidget("signed-in"));
        tx.executeWithoutResult(
                status -> auditRecorder.record(AuditEntryRequest.of("WIDGET_CHANGED", "WIDGET", entityId)));

        assertThat(saved.getCreatedBy()).isEqualTo("STAFF:42");
        assertThat(saved.getUpdatedBy()).isEqualTo("STAFF:42");
        AuditLogEntry entry = auditLog.findByEntityTypeAndEntityIdOrderByIdAsc("WIDGET", entityId)
                .getFirst();
        assertThat(entry.getCreatedBy()).isEqualTo("STAFF:42");
        assertThat(entry.getActorRole()).isEqualTo("BRANCH_MANAGER");
    }

    @Test
    void withoutAuthenticationTheActorIsSystem() {
        String entityId = UUID.randomUUID().toString();

        TestWidget saved = widgets.save(new TestWidget("job"));
        tx.executeWithoutResult(
                status -> auditRecorder.record(AuditEntryRequest.of("WIDGET_CHANGED", "WIDGET", entityId)));

        assertThat(saved.getCreatedBy()).isEqualTo("SYSTEM");
        AuditLogEntry entry = auditLog.findByEntityTypeAndEntityIdOrderByIdAsc("WIDGET", entityId)
                .getFirst();
        assertThat(entry.getCreatedBy()).isEqualTo("SYSTEM");
        assertThat(entry.getActorRole()).isNull();
    }
}

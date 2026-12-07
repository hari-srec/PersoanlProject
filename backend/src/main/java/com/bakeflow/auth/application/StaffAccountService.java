package com.bakeflow.auth.application;

import com.bakeflow.auth.StaffAccountApi;
import com.bakeflow.auth.domain.SessionRevocationReason;
import com.bakeflow.auth.infrastructure.persistence.StaffSessionRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Implementation of {@link StaffAccountApi}; joins the caller's transaction (audit is the caller's job). */
@Service
public class StaffAccountService implements StaffAccountApi {

    private final StaffSessionRepository sessions;
    private final Clock clock;

    public StaffAccountService(StaffSessionRepository sessions, Clock clock) {
        this.sessions = sessions;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int revokeAllSessionsOfOrganization(long organizationId) {
        return sessions.revokeAllActiveOfOrganization(
                organizationId, SessionRevocationReason.ADMIN_REVOKED, clock.instant());
    }
}

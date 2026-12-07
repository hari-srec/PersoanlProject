package com.bakeflow.auth.application;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.api.dto.StaffProfileResponse;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@code GET /api/v1/auth/staff/me}: the signed-in staff member, read fresh from the database. */
@Service
public class StaffProfileService {

    private final StaffUserRepository staffUsers;
    private final SessionIssuer sessionIssuer;

    public StaffProfileService(StaffUserRepository staffUsers, SessionIssuer sessionIssuer) {
        this.staffUsers = staffUsers;
        this.sessionIssuer = sessionIssuer;
    }

    @Transactional(readOnly = true)
    public StaffProfileResponse me(AuthenticatedStaff caller) {
        return sessionIssuer.profile(staffUsers.findById(caller.staffUserId()).orElseThrow());
    }
}

package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.AuthPermissions;
import com.bakeflow.shared.security.AuthenticatedOnly;
import com.bakeflow.shared.security.CurrentActor;
import com.bakeflow.shared.security.CurrentActorProvider;
import com.bakeflow.shared.security.RequiresPermission;
import com.bakeflow.support.WebLayerTestConfig;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Test-only endpoints that exercise the security configuration (never part of the application). */
@RestController
class SecurityProbeController {

    private final CurrentActorProvider actorProvider;

    SecurityProbeController(CurrentActorProvider actorProvider) {
        this.actorProvider = actorProvider;
    }

    @GetMapping("/api/v1/test-probe/permission")
    @RequiresPermission(WebLayerTestConfig.TEST_PERMISSION)
    String permission() {
        return "allowed";
    }

    @GetMapping("/api/v1/test-probe/own-profile")
    @RequiresPermission(AuthPermissions.AUTH_PROFILE_VIEW_OWN)
    String ownProfile() {
        return "own";
    }

    @GetMapping("/api/v1/test-probe/whoami")
    @AuthenticatedOnly
    Map<String, String> whoami() {
        CurrentActor actor = actorProvider.currentActor();
        Map<String, String> result = new HashMap<>();
        result.put("actorKey", actor.key());
        result.put("actorRole", actor.role());
        result.put("mdcStaffId", MDC.get(StaffMdcFilter.MDC_STAFF_ID));
        result.put("mdcSessionId", MDC.get(StaffMdcFilter.MDC_SESSION_ID));
        return result;
    }

    /** Under /api/v1/auth/staff/, so it stays reachable while a password change is required. */
    @GetMapping("/api/v1/auth/staff/test-probe")
    @AuthenticatedOnly
    String authProbe() {
        return "auth-area";
    }
}

package com.bakeflow.organization;

import com.bakeflow.shared.security.RequiresBranchWritePermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * TEST ONLY: a branch-scoped write that branch roles hold the permission for (no such production endpoint exists in
 * 3.2), so integration tests can show the same-organization 403 and the inactive-branch 409 with invalid bodies
 * (TD-21). Picked up by BranchScopeContractIT like every other branchId endpoint.
 */
@RestController
class BranchProbeController {

    static final String PATH = "/api/v1/test/branches/{branchId}/probe";

    record ProbeBody(@NotBlank String text) {}

    @PostMapping(PATH)
    @RequiresBranchWritePermission(OrganizationPermissions.ORGANIZATION_PROFILE_VIEW)
    public String probe(@PathVariable long branchId, @Valid @RequestBody ProbeBody body) {
        return "ok " + branchId;
    }
}

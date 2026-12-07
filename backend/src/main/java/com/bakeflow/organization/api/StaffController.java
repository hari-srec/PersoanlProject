package com.bakeflow.organization.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.organization.OrganizationPermissions;
import com.bakeflow.organization.api.dto.SessionResponse;
import com.bakeflow.organization.api.dto.StaffBranchesRequest;
import com.bakeflow.organization.api.dto.StaffCreateRequest;
import com.bakeflow.organization.api.dto.StaffResponse;
import com.bakeflow.organization.api.dto.StaffRoleChangeRequest;
import com.bakeflow.organization.api.dto.StaffStatusRequest;
import com.bakeflow.organization.api.dto.StaffSummaryResponse;
import com.bakeflow.organization.api.dto.StaffUpdateRequest;
import com.bakeflow.organization.api.dto.TemporaryPasswordResponse;
import com.bakeflow.organization.application.StaffManagementService;
import com.bakeflow.shared.security.RequiresPermission;
import com.bakeflow.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Staff management (staff-api.md). The permission is checked before the body is read (TD-21); who may manage whom
 * (ADR-047) is decided by the service. Responses with a temporary password are {@code no-store}.
 */
@RestController
@RequestMapping(StaffController.BASE)
@Tag(name = "Staff")
public class StaffController {

    static final String BASE = "/api/v1/staff";

    private final StaffManagementService staff;

    public StaffController(StaffManagementService staff) {
        this.staff = staff;
    }

    @GetMapping
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_VIEW)
    @Operation(summary = "Staff the caller may see")
    public PageResponse<StaffSummaryResponse> list(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @RequestParam(required = false) @Nullable Long organizationId,
            @RequestParam(required = false) @Nullable String role,
            @RequestParam(required = false) @Nullable Long branchId,
            @RequestParam(required = false) @Nullable Boolean active,
            @RequestParam(required = false) @Nullable String q,
            @PageableDefault(size = 20, sort = "fullName", direction = Sort.Direction.ASC) Pageable pageable) {
        return staff.list(caller, organizationId, role, branchId, active, q, pageable);
    }

    @PostMapping
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_MANAGE)
    @Operation(summary = "Create a staff member; returns a one-time temporary password")
    public ResponseEntity<TemporaryPasswordResponse> create(
            @AuthenticationPrincipal AuthenticatedStaff caller, @Valid @RequestBody StaffCreateRequest body) {
        TemporaryPasswordResponse created = staff.create(caller, body);
        return ResponseEntity.created(URI.create(BASE + "/" + created.staff().id()))
                .cacheControl(CacheControl.noStore())
                .body(created);
    }

    @GetMapping("/{staffId}")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_VIEW)
    @Operation(summary = "Get a staff member")
    public StaffResponse get(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long staffId) {
        return staff.get(caller, staffId);
    }

    @PutMapping("/{staffId}")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_MANAGE)
    @Operation(summary = "Update profile (name, email)")
    public StaffResponse update(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long staffId,
            @Valid @RequestBody StaffUpdateRequest body) {
        return staff.updateProfile(caller, staffId, body);
    }

    @PutMapping("/{staffId}/role")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_MANAGE)
    @Operation(summary = "Change role (revokes all sessions)")
    public StaffResponse changeRole(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long staffId,
            @Valid @RequestBody StaffRoleChangeRequest body) {
        return staff.changeRole(caller, staffId, body);
    }

    @PutMapping("/{staffId}/branches")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_MANAGE)
    @Operation(summary = "Replace branch assignments (effective on the next request)")
    public StaffResponse changeBranches(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long staffId,
            @Valid @RequestBody StaffBranchesRequest body) {
        return staff.changeBranches(caller, staffId, body);
    }

    @PostMapping("/{staffId}/deactivate")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_MANAGE)
    @Operation(summary = "Deactivate (revokes all sessions)")
    public StaffResponse deactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long staffId,
            @Valid @RequestBody StaffStatusRequest body) {
        return staff.deactivate(caller, staffId, body);
    }

    @PostMapping("/{staffId}/reactivate")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_MANAGE)
    @Operation(summary = "Reactivate")
    public StaffResponse reactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long staffId,
            @Valid @RequestBody StaffStatusRequest body) {
        return staff.reactivate(caller, staffId, body);
    }

    @PostMapping("/{staffId}/unlock")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_SECURITY_MANAGE)
    @Operation(summary = "Unlock after repeated failed logins")
    public StaffResponse unlock(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long staffId) {
        return staff.unlock(caller, staffId);
    }

    @PostMapping("/{staffId}/password-reset")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_SECURITY_MANAGE)
    @Operation(summary = "Issue a one-time temporary password (unlocks, revokes all sessions)")
    public ResponseEntity<TemporaryPasswordResponse> resetPassword(
            @AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long staffId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(staff.resetPassword(caller, staffId));
    }

    @GetMapping("/{staffId}/sessions")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_SECURITY_MANAGE)
    @Operation(summary = "Active sessions (IP masked)")
    public List<SessionResponse> sessions(
            @AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long staffId) {
        return staff.sessions(caller, staffId);
    }

    @PostMapping("/{staffId}/sessions/{sessionId}/revoke")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_SECURITY_MANAGE)
    @Operation(summary = "Sign out one session")
    public ResponseEntity<Void> revokeSession(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long staffId,
            @PathVariable long sessionId) {
        staff.revokeSession(caller, staffId, sessionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{staffId}/sessions/revoke-all")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_STAFF_SECURITY_MANAGE)
    @Operation(summary = "Sign out all sessions")
    public ResponseEntity<Void> revokeAllSessions(
            @AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long staffId) {
        staff.revokeAllSessions(caller, staffId);
        return ResponseEntity.noContent().build();
    }
}

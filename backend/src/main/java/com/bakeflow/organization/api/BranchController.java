package com.bakeflow.organization.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.organization.OrganizationPermissions;
import com.bakeflow.organization.api.dto.BranchCreateRequest;
import com.bakeflow.organization.api.dto.BranchResponse;
import com.bakeflow.organization.api.dto.BranchSummaryResponse;
import com.bakeflow.organization.api.dto.BranchUpdateRequest;
import com.bakeflow.organization.api.dto.OpeningHoursRequest;
import com.bakeflow.organization.api.dto.StaffSummaryResponse;
import com.bakeflow.organization.api.dto.VersionRequest;
import com.bakeflow.organization.application.BranchService;
import com.bakeflow.organization.application.StaffManagementService;
import com.bakeflow.shared.security.InactiveBranchAllowed;
import com.bakeflow.shared.security.RequiresBranchPermission;
import com.bakeflow.shared.security.RequiresBranchWritePermission;
import com.bakeflow.shared.security.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.jspecify.annotations.Nullable;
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

/** Branches of the caller's organization (branch-api.md). Branch scope is checked before the body is read. */
@RestController
@RequestMapping(BranchController.BASE)
@Tag(name = "Branches")
public class BranchController {

    static final String BASE = "/api/v1/branches";

    private final BranchService branches;
    private final StaffManagementService staff;

    public BranchController(BranchService branches, StaffManagementService staff) {
        this.branches = branches;
        this.staff = staff;
    }

    @GetMapping
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_BRANCH_VIEW)
    @Operation(summary = "Branches the caller may access (header branch switcher)")
    public List<BranchSummaryResponse> list(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @RequestParam(required = false) @Nullable String active) {
        return branches.list(caller, active);
    }

    @PostMapping
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_BRANCH_MANAGE)
    @Operation(summary = "Create a branch")
    public ResponseEntity<BranchResponse> create(
            @AuthenticationPrincipal AuthenticatedStaff caller, @Valid @RequestBody BranchCreateRequest body) {
        BranchResponse created = branches.create(caller, body);
        return ResponseEntity.created(URI.create(BASE + "/" + created.id())).body(created);
    }

    @GetMapping("/{branchId}")
    @RequiresBranchPermission(OrganizationPermissions.ORGANIZATION_BRANCH_VIEW)
    @Operation(summary = "Get a branch")
    public BranchResponse get(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long branchId) {
        return branches.get(caller, branchId);
    }

    @PutMapping("/{branchId}")
    @RequiresBranchWritePermission(OrganizationPermissions.ORGANIZATION_BRANCH_MANAGE)
    @Operation(summary = "Update a branch (the code cannot change)")
    public BranchResponse update(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @Valid @RequestBody BranchUpdateRequest body) {
        return branches.update(caller, branchId, body);
    }

    @PutMapping("/{branchId}/opening-hours")
    @RequiresBranchWritePermission(OrganizationPermissions.ORGANIZATION_BRANCH_MANAGE)
    @Operation(summary = "Replace the weekly opening hours")
    public BranchResponse replaceOpeningHours(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @Valid @RequestBody OpeningHoursRequest body) {
        return branches.replaceOpeningHours(caller, branchId, body);
    }

    @PostMapping("/{branchId}/deactivate")
    @RequiresBranchWritePermission(OrganizationPermissions.ORGANIZATION_BRANCH_MANAGE)
    @Operation(summary = "Deactivate a branch")
    public BranchResponse deactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @Valid @RequestBody VersionRequest body) {
        return branches.deactivate(caller, branchId, body.version());
    }

    @PostMapping("/{branchId}/reactivate")
    @RequiresBranchPermission(OrganizationPermissions.ORGANIZATION_BRANCH_MANAGE)
    @InactiveBranchAllowed
    @Operation(summary = "Reactivate a branch (the only write allowed on an inactive branch)")
    public BranchResponse reactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @Valid @RequestBody VersionRequest body) {
        return branches.reactivate(caller, branchId, body.version());
    }

    @GetMapping("/{branchId}/staff")
    @RequiresBranchPermission(OrganizationPermissions.ORGANIZATION_STAFF_VIEW)
    @Operation(summary = "Staff assigned to the branch (active and inactive)")
    public List<StaffSummaryResponse> staff(
            @AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long branchId) {
        return staff.listOfBranch(caller, branchId);
    }
}

package com.bakeflow.organization.api;

import com.bakeflow.organization.OrganizationPermissions;
import com.bakeflow.organization.api.dto.BranchResponse;
import com.bakeflow.organization.api.dto.OrganizationRequest;
import com.bakeflow.organization.api.dto.OrganizationResponse;
import com.bakeflow.organization.api.dto.OrganizationUpdateRequest;
import com.bakeflow.organization.api.dto.VersionRequest;
import com.bakeflow.organization.application.BranchService;
import com.bakeflow.organization.application.OrganizationService;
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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Platform organization management for SUPER_ADMIN (organization-api.md §4). */
@RestController
@RequestMapping(PlatformOrganizationController.BASE)
@Tag(name = "Platform organizations")
public class PlatformOrganizationController {

    static final String BASE = "/api/v1/platform/organizations";

    private final OrganizationService organizations;
    private final BranchService branches;

    public PlatformOrganizationController(OrganizationService organizations, BranchService branches) {
        this.organizations = organizations;
        this.branches = branches;
    }

    @GetMapping
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_ORGANIZATION_MANAGE)
    @Operation(summary = "List organizations")
    public PageResponse<OrganizationResponse> list(
            @RequestParam(required = false) @Nullable Boolean active,
            @PageableDefault(size = 20, sort = "displayName", direction = Sort.Direction.ASC) Pageable pageable) {
        return organizations.list(active, pageable);
    }

    @PostMapping
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_ORGANIZATION_MANAGE)
    @Operation(summary = "Create an organization with default settings")
    public ResponseEntity<OrganizationResponse> create(@Valid @RequestBody OrganizationRequest body) {
        OrganizationResponse created = organizations.create(body);
        return ResponseEntity.created(URI.create(BASE + "/" + created.id())).body(created);
    }

    @GetMapping("/{organizationId}")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_ORGANIZATION_MANAGE)
    @Operation(summary = "Get an organization")
    public OrganizationResponse get(@PathVariable long organizationId) {
        return organizations.get(organizationId);
    }

    @PutMapping("/{organizationId}")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_ORGANIZATION_MANAGE)
    @Operation(summary = "Update an organization's profile")
    public OrganizationResponse update(
            @PathVariable long organizationId, @Valid @RequestBody OrganizationUpdateRequest body) {
        return organizations.update(organizationId, body);
    }

    @PostMapping("/{organizationId}/deactivate")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_ORGANIZATION_MANAGE)
    @Operation(summary = "Deactivate an organization and revoke its staff sessions")
    public OrganizationResponse deactivate(@PathVariable long organizationId, @Valid @RequestBody VersionRequest body) {
        return organizations.deactivate(organizationId, body.version());
    }

    @PostMapping("/{organizationId}/reactivate")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_ORGANIZATION_MANAGE)
    @Operation(summary = "Reactivate an organization")
    public OrganizationResponse reactivate(@PathVariable long organizationId, @Valid @RequestBody VersionRequest body) {
        return organizations.reactivate(organizationId, body.version());
    }

    @GetMapping("/{organizationId}/branches")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_ORGANIZATION_MANAGE)
    @Operation(summary = "Read-only branch list of an organization (support)")
    public List<BranchResponse> branches(@PathVariable long organizationId) {
        return branches.listOfOrganization(organizationId);
    }
}

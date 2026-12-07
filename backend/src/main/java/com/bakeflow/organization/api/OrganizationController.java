package com.bakeflow.organization.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.organization.OrganizationPermissions;
import com.bakeflow.organization.api.dto.OrganizationResponse;
import com.bakeflow.organization.api.dto.OrganizationSettingsResponse;
import com.bakeflow.organization.api.dto.OrganizationSettingsUpdateRequest;
import com.bakeflow.organization.api.dto.OrganizationUpdateRequest;
import com.bakeflow.organization.application.OrganizationService;
import com.bakeflow.organization.application.OrganizationSettingsService;
import com.bakeflow.shared.security.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's own organization and its settings (organization-api.md §5–6). The organization is always taken from
 * the access token, never from the URL (ADR-049).
 */
@RestController
@RequestMapping("/api/v1/organization")
@Tag(name = "Own organization")
public class OrganizationController {

    private final OrganizationService organizations;
    private final OrganizationSettingsService settings;

    public OrganizationController(OrganizationService organizations, OrganizationSettingsService settings) {
        this.organizations = organizations;
        this.settings = settings;
    }

    @GetMapping
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_PROFILE_VIEW)
    @Operation(summary = "Get own organization")
    public OrganizationResponse get(@AuthenticationPrincipal AuthenticatedStaff caller) {
        return organizations.getOwn(caller);
    }

    @PutMapping
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_PROFILE_MANAGE)
    @Operation(summary = "Update own organization profile")
    public OrganizationResponse update(
            @AuthenticationPrincipal AuthenticatedStaff caller, @Valid @RequestBody OrganizationUpdateRequest body) {
        return organizations.updateOwn(caller, body);
    }

    @GetMapping("/settings")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_SETTINGS_VIEW)
    @Operation(summary = "Get organization settings")
    public OrganizationSettingsResponse getSettings(@AuthenticationPrincipal AuthenticatedStaff caller) {
        return settings.getOwn(caller);
    }

    @PutMapping("/settings")
    @RequiresPermission(OrganizationPermissions.ORGANIZATION_SETTINGS_MANAGE)
    @Operation(summary = "Update organization settings")
    public OrganizationSettingsResponse updateSettings(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @Valid @RequestBody OrganizationSettingsUpdateRequest body) {
        return settings.updateOwn(caller, body);
    }
}

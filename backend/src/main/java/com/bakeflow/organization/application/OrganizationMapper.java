package com.bakeflow.organization.application;

import com.bakeflow.organization.AccessibleBranch;
import com.bakeflow.organization.OrganizationSettings;
import com.bakeflow.organization.api.dto.AddressResponse;
import com.bakeflow.organization.api.dto.BranchResponse;
import com.bakeflow.organization.api.dto.BranchSummaryResponse;
import com.bakeflow.organization.api.dto.OpeningHoursDto;
import com.bakeflow.organization.api.dto.OrganizationResponse;
import com.bakeflow.organization.api.dto.OrganizationSettingsResponse;
import com.bakeflow.organization.domain.Branch;
import com.bakeflow.organization.domain.DailyHours;
import com.bakeflow.organization.domain.Gstin;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationSetting;
import com.bakeflow.organization.domain.PostalAddress;
import com.bakeflow.shared.mapping.BakeFlowMapperConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Entity → response mapping (ADR-022). Unmapped target properties are compile errors. */
@Mapper(config = BakeFlowMapperConfig.class)
public interface OrganizationMapper {

    OrganizationResponse toResponse(Organization organization);

    AddressResponse toResponse(PostalAddress address);

    OrganizationSettingsResponse toResponse(OrganizationSetting setting);

    OrganizationSettings toSettings(OrganizationSetting setting);

    @Mapping(target = "hasPickup", expression = "java(branch.hasPickup())")
    @Mapping(target = "hasDelivery", expression = "java(branch.hasDelivery())")
    BranchResponse toResponse(Branch branch);

    BranchSummaryResponse toSummary(AccessibleBranch branch);

    default OpeningHoursDto toDto(DailyHours hours) {
        return new OpeningHoursDto(hours.day().getValue(), hours.closed(), hours.opensAt(), hours.closesAt());
    }

    default String gstinValue(Gstin gstin) {
        return gstin.value();
    }
}

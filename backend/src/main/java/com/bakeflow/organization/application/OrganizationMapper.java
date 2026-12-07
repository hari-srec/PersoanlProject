package com.bakeflow.organization.application;

import com.bakeflow.organization.OrganizationSettings;
import com.bakeflow.organization.api.dto.AddressResponse;
import com.bakeflow.organization.api.dto.OrganizationResponse;
import com.bakeflow.organization.api.dto.OrganizationSettingsResponse;
import com.bakeflow.organization.domain.Gstin;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationSetting;
import com.bakeflow.organization.domain.PostalAddress;
import com.bakeflow.shared.mapping.BakeFlowMapperConfig;
import org.mapstruct.Mapper;

/** Entity → response mapping (ADR-022). Unmapped target properties are compile errors. */
@Mapper(config = BakeFlowMapperConfig.class)
public interface OrganizationMapper {

    OrganizationResponse toResponse(Organization organization);

    AddressResponse toResponse(PostalAddress address);

    OrganizationSettingsResponse toResponse(OrganizationSetting setting);

    OrganizationSettings toSettings(OrganizationSetting setting);

    default String gstinValue(Gstin gstin) {
        return gstin.value();
    }
}

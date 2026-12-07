package com.bakeflow.auth.application;

import com.bakeflow.auth.api.dto.RoleResponse;
import com.bakeflow.auth.api.dto.StaffProfileResponse;
import com.bakeflow.auth.domain.Role;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.shared.mapping.BakeFlowMapperConfig;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Entity → response mapping (ADR-022). Unmapped target properties are compile errors. Call inside a transaction. */
@Mapper(config = BakeFlowMapperConfig.class)
public interface StaffProfileMapper {

    @Mapping(target = "id", source = "staff.id")
    @Mapping(target = "username", source = "staff.username")
    @Mapping(target = "fullName", source = "staff.fullName")
    @Mapping(target = "email", source = "staff.email")
    @Mapping(target = "organizationId", source = "staff.organizationId")
    @Mapping(target = "role", source = "staff.role")
    @Mapping(target = "permissions", source = "permissions")
    @Mapping(target = "passwordChangeRequired", source = "staff.passwordChangeRequired")
    StaffProfileResponse toResponse(StaffUser staff, List<String> permissions);

    RoleResponse toRoleResponse(Role role);
}

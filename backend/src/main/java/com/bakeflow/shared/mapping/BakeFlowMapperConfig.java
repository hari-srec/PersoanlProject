package com.bakeflow.shared.mapping;

import org.mapstruct.MapperConfig;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

/**
 * Every MapStruct mapper uses {@code @Mapper(config = BakeFlowMapperConfig.class)} (ADR-022, checked by
 * ArchitectureTest): generated mappers are Spring beans, and an unmapped target property is a compile error.
 */
@MapperConfig(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BakeFlowMapperConfig {}

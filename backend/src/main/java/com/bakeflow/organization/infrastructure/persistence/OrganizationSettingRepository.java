package com.bakeflow.organization.infrastructure.persistence;

import com.bakeflow.organization.domain.OrganizationSetting;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Settings, one row per organization; always looked up by organization (ADR-049). */
public interface OrganizationSettingRepository extends Repository<OrganizationSetting, Long> {

    OrganizationSetting save(OrganizationSetting setting);

    /** Saves and flushes, so the response carries the new {@code version}. */
    OrganizationSetting saveAndFlush(OrganizationSetting setting);

    Optional<OrganizationSetting> findByOrganizationId(Long organizationId);
}

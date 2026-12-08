package com.bakeflow.catalog.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.regex.Pattern;

/** An HSN code configured by the organization (ADR-006); its rates live in {@link GstRate}. The code is immutable. */
@Entity
@Table(name = "hsn_code")
public class HsnCode extends BaseEntity implements OrganizationOwned {

    private static final Pattern CODE = Pattern.compile("^([0-9]{4}|[0-9]{6}|[0-9]{8})$");

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "code", nullable = false, updatable = false, length = 8)
    private String code;

    @Column(name = "description", nullable = false, length = 200)
    private String description;

    protected HsnCode() {
        this.organizationId = 0L;
        this.code = "";
        this.description = "";
    }

    private HsnCode(Long organizationId, String code, String description) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        if (!CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("code must be 4, 6 or 8 digits");
        }
        this.code = code;
        this.description = Texts.required(description, "description", 200);
    }

    public static HsnCode create(Long organizationId, String code, String description) {
        return new HsnCode(organizationId, code, description);
    }

    public void describe(String description) {
        this.description = Texts.required(description, "description", 200);
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }
}

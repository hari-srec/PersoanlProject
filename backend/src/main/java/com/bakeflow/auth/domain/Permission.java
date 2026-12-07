package com.bakeflow.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/** A permission code (reference data, changed only by migrations; ADR-036). */
@Entity
@Immutable
@Table(name = "permission")
public class Permission {

    @Id
    private Long id;

    @Column(name = "code", nullable = false, length = 60)
    private String code;

    @Column(name = "module", nullable = false, length = 30)
    private String module;

    @Column(name = "description", nullable = false, length = 200)
    private String description;

    protected Permission() {
        // for JPA; rows come from migrations only
        this.id = 0L;
        this.code = "";
        this.module = "";
        this.description = "";
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getModule() {
        return module;
    }

    public String getDescription() {
        return description;
    }
}

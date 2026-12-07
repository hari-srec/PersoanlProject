package com.bakeflow.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;
import org.hibernate.annotations.Immutable;

/**
 * A staff role (reference data, changed only by migrations; AS-22, ADR-036). The permission grants are read through
 * {@code role_permission}; the application never writes them.
 */
@Entity
@Immutable
@Table(name = "role")
public class Role {

    @Id
    private Long id;

    @Column(name = "code", nullable = false, length = 30)
    private String code;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 20)
    private RoleScope scope;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "role_permission",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    protected Role() {
        // for JPA; rows come from migrations only
        this.id = 0L;
        this.code = "";
        this.name = "";
        this.scope = RoleScope.BRANCH;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public RoleScope getScope() {
        return scope;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    /** Lazily loaded; read inside a transaction or through a fetch-join query. */
    public Set<Permission> getPermissions() {
        return Set.copyOf(permissions);
    }
}

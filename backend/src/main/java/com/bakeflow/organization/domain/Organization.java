package com.bakeflow.organization.domain;

import com.bakeflow.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A bakery business, the tenant root (FR-ADM-01, AS-02). It has no {@code organization_id} itself, so it is not
 * {@code OrganizationOwned}. One GSTIN per organization, Tamil Nadu only (AS-03, AS-04).
 */
@Entity
@Table(name = "organization")
public class Organization extends BaseEntity {

    private static final String TAMIL_NADU = "Tamil Nadu";

    @Column(name = "legal_name", nullable = false, length = 200)
    private String legalName;

    @Column(name = "display_name", nullable = false, length = 150)
    private String displayName;

    @Column(name = "gstin", nullable = false, length = 15, columnDefinition = "char(15)")
    private String gstin;

    @Column(name = "state_code", nullable = false, length = 2, columnDefinition = "char(2)")
    private String stateCode;

    @Column(name = "state_name", nullable = false, length = 50)
    private String stateName;

    @Embedded
    private @Nullable PostalAddress address;

    @Column(name = "phone", nullable = false, length = 15)
    private String phone;

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Organization() {
        // for JPA
        this.legalName = "";
        this.displayName = "";
        this.gstin = "";
        this.stateCode = Gstin.TAMIL_NADU_STATE_CODE;
        this.stateName = TAMIL_NADU;
        this.address = null;
        this.phone = "";
        this.email = "";
    }

    private Organization(
            String legalName, String displayName, Gstin gstin, PostalAddress address, String phone, String email) {
        this.legalName = ContactRules.requireText(legalName, "legalName", 200);
        this.displayName = ContactRules.requireText(displayName, "displayName", 150);
        this.gstin = gstin.value();
        this.stateCode = gstin.stateCode();
        this.stateName = TAMIL_NADU;
        this.address = Objects.requireNonNull(address, "address");
        this.phone = ContactRules.phone(phone);
        this.email = ContactRules.email(email);
    }

    /** Creates an active organization. The caller also creates its settings row (ADR-044). */
    public static Organization create(
            String legalName, String displayName, Gstin gstin, PostalAddress address, String phone, String email) {
        return new Organization(legalName, displayName, gstin, address, phone, email);
    }

    /** Replaces the editable profile fields (GSTIN changes go through {@link #changeGstin}). */
    public void updateProfile(String legalName, String displayName, PostalAddress address, String phone, String email) {
        this.legalName = ContactRules.requireText(legalName, "legalName", 200);
        this.displayName = ContactRules.requireText(displayName, "displayName", 150);
        this.address = Objects.requireNonNull(address, "address");
        this.phone = ContactRules.phone(phone);
        this.email = ContactRules.email(email);
    }

    /** Sets a new GSTIN; the state code follows it. */
    public void changeGstin(Gstin newGstin) {
        this.gstin = newGstin.value();
        this.stateCode = newGstin.stateCode();
    }

    public void deactivate() {
        this.active = false;
    }

    public void reactivate() {
        this.active = true;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Gstin getGstin() {
        return new Gstin(gstin);
    }

    public String getStateCode() {
        return stateCode;
    }

    public String getStateName() {
        return stateName;
    }

    public PostalAddress getAddress() {
        return Objects.requireNonNull(address, "address");
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public boolean isActive() {
        return active;
    }
}

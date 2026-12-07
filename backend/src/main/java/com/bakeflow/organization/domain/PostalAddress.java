package com.bakeflow.organization.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.jspecify.annotations.Nullable;

/** A postal address in India (organization and branch). Validated and trimmed on creation. */
@Embeddable
public record PostalAddress(
        @Column(name = "address_line1", nullable = false, length = 150)
        String line1,

        @Column(name = "address_line2", length = 150) @Nullable
        String line2,

        @Column(name = "city", nullable = false, length = 80)
        String city,

        @Column(name = "pincode", nullable = false, length = 6, columnDefinition = "char(6)")
        String pincode) {

    public PostalAddress {
        line1 = ContactRules.requireText(line1, "addressLine1", 150);
        line2 = ContactRules.optionalText(line2, "addressLine2", 150);
        city = ContactRules.requireText(city, "city", 80);
        pincode = ContactRules.pincode(pincode);
    }
}

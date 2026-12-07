package com.bakeflow.organization.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A shop of the organization (FR-ADM-02). The {@code code} (three capital letters, invoice prefix, ADR-010) is set
 * once and never changes or gets reused (ADR-045); there is deliberately no setter. Branches are deactivated, never
 * deleted. Owns exactly seven {@link BranchOpeningHours} rows.
 */
@Entity
@Table(name = "branch")
public class Branch extends BaseEntity implements OrganizationOwned {

    /** Default schedule when none is given: every day 07:00–21:00 IST (branch-api.md). */
    public static final LocalTime DEFAULT_OPENS_AT = LocalTime.of(7, 0);

    public static final LocalTime DEFAULT_CLOSES_AT = LocalTime.of(21, 0);

    private static final Pattern CODE = Pattern.compile("^[A-Z]{3}$");

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "code", nullable = false, updatable = false, length = 3, columnDefinition = "char(3)")
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Embedded
    private @Nullable PostalAddress address;

    @Column(name = "phone", nullable = false, length = 15)
    private String phone;

    @Column(name = "has_pickup", nullable = false)
    private boolean pickup;

    @Column(name = "has_delivery", nullable = false)
    private boolean delivery;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "branch", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("dayOfWeek")
    private List<BranchOpeningHours> openingHours = new ArrayList<>();

    protected Branch() {
        // for JPA
        this.organizationId = 0L;
        this.code = "";
        this.name = "";
        this.phone = "";
    }

    @SuppressWarnings("java:S107") // one argument per required field
    private Branch(
            Long organizationId,
            String code,
            String name,
            PostalAddress address,
            String phone,
            boolean pickup,
            boolean delivery) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.code = validateCode(code);
        this.name = ContactRules.requireText(name, "name", 100);
        this.address = Objects.requireNonNull(address, "address");
        this.phone = ContactRules.phone(phone);
        this.pickup = pickup;
        this.delivery = delivery;
    }

    /**
     * Creates an active branch with the given weekly schedule, or the default schedule when {@code hours} is null.
     * Uniqueness of code and name is checked by the caller and the database.
     */
    @SuppressWarnings("java:S107")
    public static Branch create(
            Long organizationId,
            String code,
            String name,
            PostalAddress address,
            String phone,
            boolean pickup,
            boolean delivery,
            @Nullable List<DailyHours> hours) {
        Branch branch = new Branch(organizationId, code, name, address, phone, pickup, delivery);
        Map<DayOfWeek, DailyHours> week = toWeek(hours == null ? defaultWeek() : hours);
        week.values().forEach(day -> branch.openingHours.add(new BranchOpeningHours(branch, day)));
        return branch;
    }

    /** Seven days, each 07:00–21:00. */
    public static List<DailyHours> defaultWeek() {
        return Arrays.stream(DayOfWeek.values())
                .map(day -> DailyHours.open(day, DEFAULT_OPENS_AT, DEFAULT_CLOSES_AT))
                .toList();
    }

    /** Validates that the schedule names each of the seven days exactly once; returns it Monday first. */
    public static List<DailyHours> requireFullWeek(List<DailyHours> hours) {
        return List.copyOf(toWeek(hours).values());
    }

    /** Validates a three-capital-letter code (rejects {@code ann}, {@code ANNA}, {@code A1N}). */
    public static String validateCode(String code) {
        if (!CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("code must be exactly three capital letters A-Z");
        }
        return code;
    }

    /** Replaces the editable fields; the code is immutable (ADR-045). */
    public void updateDetails(String name, PostalAddress address, String phone, boolean pickup, boolean delivery) {
        this.name = ContactRules.requireText(name, "name", 100);
        this.address = Objects.requireNonNull(address, "address");
        this.phone = ContactRules.phone(phone);
        this.pickup = pickup;
        this.delivery = delivery;
    }

    /** Replaces the weekly schedule; the seven rows are updated in place. Requires each weekday exactly once. */
    public void replaceOpeningHours(List<DailyHours> hours) {
        Map<DayOfWeek, DailyHours> week = toWeek(hours);
        for (BranchOpeningHours row : openingHours) {
            row.apply(week.get(row.getDayOfWeek()));
        }
    }

    public void deactivate() {
        this.active = false;
    }

    public void reactivate() {
        this.active = true;
    }

    private static Map<DayOfWeek, DailyHours> toWeek(List<DailyHours> hours) {
        Map<DayOfWeek, DailyHours> week = new EnumMap<>(DayOfWeek.class);
        for (DailyHours day : hours) {
            if (week.put(day.day(), day) != null) {
                throw new IllegalArgumentException("opening hours list " + day.day() + " more than once");
            }
        }
        if (week.size() != DayOfWeek.values().length) {
            throw new IllegalArgumentException("opening hours must contain each of the seven days exactly once");
        }
        return week;
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public PostalAddress getAddress() {
        return Objects.requireNonNull(address, "address");
    }

    public String getPhone() {
        return phone;
    }

    public boolean hasPickup() {
        return pickup;
    }

    public boolean hasDelivery() {
        return delivery;
    }

    public boolean isActive() {
        return active;
    }

    /** Monday first; load inside a transaction (lazy). */
    public List<DailyHours> getOpeningHours() {
        return openingHours.stream().map(BranchOpeningHours::toDailyHours).toList();
    }
}

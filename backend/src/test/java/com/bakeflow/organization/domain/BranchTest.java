package com.bakeflow.organization.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class BranchTest {

    static final PostalAddress ADDRESS = new PostalAddress(" 12 2nd Avenue ", null, "Chennai", "600040");

    static Branch branch(String code) {
        return Branch.create(1L, code, "Anna Nagar", ADDRESS, "+914426200001", true, false, null);
    }

    @Test
    void createsActiveBranchWithDefaultSchedule() {
        Branch branch = branch("ANN");

        assertThat(branch.getOrganizationId()).isEqualTo(1L);
        assertThat(branch.getCode()).isEqualTo("ANN");
        assertThat(branch.isActive()).isTrue();
        assertThat(branch.hasPickup()).isTrue();
        assertThat(branch.hasDelivery()).isFalse();
        assertThat(branch.getAddress().line1()).isEqualTo("12 2nd Avenue");
        assertThat(branch.getOpeningHours())
                .hasSize(7)
                .allSatisfy(h -> {
                    assertThat(h.closed()).isFalse();
                    assertThat(h.opensAt()).isEqualTo(LocalTime.of(7, 0));
                    assertThat(h.closesAt()).isEqualTo(LocalTime.of(21, 0));
                })
                .extracting(DailyHours::day)
                .containsExactly(DayOfWeek.values());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ann", "ANNA", "A1N", "AN", "", "ÄNN"})
    void rejectsInvalidCodes(String code) {
        assertThatIllegalArgumentException().isThrownBy(() -> branch(code)).withMessageContaining("three capital");
    }

    @Test
    void codeHasNoSetterAndIsNotUpdatable() {
        assertThat(Branch.class.getMethods()).extracting(m -> m.getName()).doesNotContain("setCode", "changeCode");
    }

    @Test
    void rejectsInvalidContactData() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Branch.create(1L, "ANN", " ", ADDRESS, "+914426200001", true, false, null));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Branch.create(1L, "ANN", "Anna Nagar", ADDRESS, "04426200001", true, false, null))
                .withMessageContaining("E.164");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PostalAddress("x", null, "Chennai", "060004"))
                .withMessageContaining("pincode");
    }

    @Test
    void createsWithAGivenScheduleAndReplacesItInPlace() {
        List<DailyHours> week = new ArrayList<>(Branch.defaultWeek());
        week.set(6, DailyHours.closedOn(DayOfWeek.SUNDAY));
        Branch branch = Branch.create(1L, "TNG", "T. Nagar", ADDRESS, "+914426200002", true, false, week);
        assertThat(branch.getOpeningHours().get(6).closed()).isTrue();

        week.set(0, DailyHours.open(DayOfWeek.MONDAY, LocalTime.of(8, 30), LocalTime.of(20, 0)));
        week.set(6, DailyHours.open(DayOfWeek.SUNDAY, LocalTime.of(9, 0), LocalTime.of(13, 0)));
        @SuppressWarnings("unchecked")
        List<BranchOpeningHours> rows = (List<BranchOpeningHours>) ReflectionTestUtils.getField(branch, "openingHours");
        List<BranchOpeningHours> before = List.copyOf(rows);

        branch.replaceOpeningHours(week);

        assertThat(rows).containsExactlyElementsOf(before); // same row objects, updated in place
        assertThat(branch.getOpeningHours().get(0).opensAt()).isEqualTo(LocalTime.of(8, 30));
        assertThat(branch.getOpeningHours().get(6).closesAt()).isEqualTo(LocalTime.of(13, 0));
    }

    @Test
    void scheduleNeedsEachDayExactlyOnce() {
        Branch branch = branch("ANN");
        List<DailyHours> sixDays = Branch.defaultWeek().subList(0, 6);
        List<DailyHours> mondayTwice = new ArrayList<>(Branch.defaultWeek());
        mondayTwice.set(6, mondayTwice.get(0));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> branch.replaceOpeningHours(sixDays))
                .withMessageContaining("seven days");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> branch.replaceOpeningHours(mondayTwice))
                .withMessageContaining("MONDAY more than once");
        assertThatIllegalArgumentException()
                .isThrownBy(
                        () -> Branch.create(1L, "ANN", "Anna Nagar", ADDRESS, "+914426200001", true, false, sixDays));
    }

    @Test
    void dailyHoursRules() {
        LocalTime nine = LocalTime.of(9, 0);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> DailyHours.open(DayOfWeek.MONDAY, nine, nine))
                .withMessageContaining("before");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> DailyHours.open(DayOfWeek.MONDAY, LocalTime.of(22, 0), LocalTime.of(2, 0)))
                .withMessageContaining("before");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DailyHours(DayOfWeek.MONDAY, true, nine, null))
                .withMessageContaining("closed day");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DailyHours(DayOfWeek.MONDAY, false, nine, null))
                .withMessageContaining("required");
        assertThat(DailyHours.closedOn(DayOfWeek.TUESDAY).opensAt()).isNull();
    }

    @Test
    void deactivateAndReactivateAndUpdateDetails() {
        Branch branch = branch("ANN");
        branch.deactivate();
        assertThat(branch.isActive()).isFalse();
        branch.reactivate();
        assertThat(branch.isActive()).isTrue();

        branch.updateDetails("Anna Nagar West", ADDRESS, "+914426200009", false, true);
        assertThat(branch.getName()).isEqualTo("Anna Nagar West");
        assertThat(branch.getPhone()).isEqualTo("+914426200009");
        assertThat(branch.hasPickup()).isFalse();
        assertThat(branch.hasDelivery()).isTrue();
        assertThat(branch.getCode()).isEqualTo("ANN");
    }

    @Test
    void assignmentRequiresABranchOfTheSameOrganization() {
        Branch branch = branch("ANN");
        ReflectionTestUtils.setField(branch, "id", 10L);

        StaffBranchAssignment assignment = StaffBranchAssignment.of(1L, 21L, branch);
        assertThat(assignment.getOrganizationId()).isEqualTo(1L);
        assertThat(assignment.getStaffUserId()).isEqualTo(21L);
        assertThat(assignment.getBranchId()).isEqualTo(10L);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> StaffBranchAssignment.of(2L, 21L, branch))
                .withMessageContaining("another organization");
    }
}

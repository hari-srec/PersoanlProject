package com.bakeflow.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CurrentActorTest {

    @Test
    void staffActorCarriesKeyAndRole() {
        CurrentActor actor = CurrentActor.staff(12, "BRANCH_MANAGER");

        assertThat(actor.key()).isEqualTo("STAFF:12");
        assertThat(actor.role()).isEqualTo("BRANCH_MANAGER");
    }

    @Test
    void systemAndAnonymousHaveNoRole() {
        assertThat(CurrentActor.SYSTEM.key()).isEqualTo("SYSTEM");
        assertThat(CurrentActor.SYSTEM.role()).isNull();
        assertThat(CurrentActor.ANONYMOUS.key()).isEqualTo("ANONYMOUS");
        assertThat(CurrentActor.ANONYMOUS.role()).isNull();
    }

    @Test
    void rejectsMalformedKeysAndRoles() {
        assertThatThrownBy(() -> new CurrentActor("staff:12", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CurrentActor("STAFF:0", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CurrentActor("STAFF:12", "branch manager"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CurrentActor.staff(12, "R".repeat(31))).isInstanceOf(IllegalArgumentException.class);
    }
}

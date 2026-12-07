package com.bakeflow.organization.infrastructure.devdata;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.DevelopmentPasswords;
import com.bakeflow.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Profile;

/** ADR-052: neither the seeder nor the known-password capability exists outside the {@code dev} profile. */
@IntegrationTest
class DevDataSeederProfileIT {

    @Autowired
    ApplicationContext context;

    @Test
    void seederAndDevelopmentPasswordsAreAbsentOutsideDev() {
        assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("test");
        assertThat(context.getBeanNamesForType(DevDataSeeder.class)).isEmpty();
        assertThat(context.getBeanNamesForType(DevelopmentPasswords.class)).isEmpty();
        assertThat(DevDataSeeder.class.getAnnotation(Profile.class).value()).containsExactly("dev");
    }
}

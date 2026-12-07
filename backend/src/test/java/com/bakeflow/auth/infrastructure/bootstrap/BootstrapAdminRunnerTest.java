package com.bakeflow.auth.infrastructure.bootstrap;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bakeflow.auth.application.BootstrapAdminService;
import com.bakeflow.auth.infrastructure.security.AuthProperties;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.dao.DuplicateKeyException;

class BootstrapAdminRunnerTest {

    private static final String SECRET = "//Epz/gQsqE57vABlYaCgcV0oFQ22i4MyM+XAMNGOA1FgszXmeKX4lr0Z5Moe76Y";

    private static AuthProperties properties(boolean enabled) {
        return new AuthProperties(
                new AuthProperties.Jwt(SECRET, "bakeflow", "bakeflow-api"),
                Duration.ofMinutes(15),
                Duration.ofHours(12),
                new AuthProperties.RefreshCookie("bakeflow_staff_refresh", true),
                List.of("http://localhost:5173"),
                new AuthProperties.Lockout(5, Duration.ofMinutes(15), Duration.ofMinutes(15)),
                new AuthProperties.Password(12, List.of("bakery")),
                new AuthProperties.Bootstrap(enabled, "vikram", "warm bread at dawn", "Vikram"));
    }

    @Test
    void doesNothingWhenDisabled() {
        BootstrapAdminService service = mock(BootstrapAdminService.class);
        new BootstrapAdminRunner(service, properties(false)).run(new DefaultApplicationArguments());
        verify(service, never()).bootstrapIfNoStaff(any(), any(), any());
    }

    @Test
    void passesTheConfiguredValues() {
        BootstrapAdminService service = mock(BootstrapAdminService.class);
        new BootstrapAdminRunner(service, properties(true)).run(new DefaultApplicationArguments());
        verify(service).bootstrapIfNoStaff("vikram", "warm bread at dawn", "Vikram");
    }

    @Test
    void concurrentCreationByAnotherInstanceIsTolerated() {
        BootstrapAdminService service = mock(BootstrapAdminService.class);
        when(service.bootstrapIfNoStaff(any(), any(), any())).thenThrow(new DuplicateKeyException("duplicate"));
        assertThatCode(() -> new BootstrapAdminRunner(service, properties(true)).run(new DefaultApplicationArguments()))
                .doesNotThrowAnyException();
    }

    @Test
    void configurationProblemsStopStartUp() {
        BootstrapAdminService service = mock(BootstrapAdminService.class);
        when(service.bootstrapIfNoStaff(any(), any(), any())).thenThrow(new IllegalStateException("missing"));
        assertThatThrownBy(() ->
                        new BootstrapAdminRunner(service, properties(true)).run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void propertiesNeverPrintTheBootstrapPassword() {
        org.assertj.core.api.Assertions.assertThat(properties(true).toString())
                .doesNotContain("warm bread at dawn")
                .doesNotContain(SECRET);
    }
}

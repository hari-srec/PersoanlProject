package com.bakeflow.shared.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bakeflow.shared.web.CorrelationId;
import com.bakeflow.shared.web.CorrelationIdFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Verifies the standard error shape (ADR-028) for every error category. */
class GlobalExceptionHandlerTest {

    private static final String TRACE = "trace-test-0001";

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ErrorTriggerController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new CorrelationIdFilter())
                .build();
    }

    @Test
    void validationErrorReturns400WithFieldErrors() throws Exception {
        mvc.perform(post("/test/errors/validate")
                        .header(CorrelationId.HEADER, TRACE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("SHARED_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.type").value("urn:bakeflow:problem:shared-validation-failed"))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.instance").value("/test/errors/validate"))
                .andExpect(jsonPath("$.traceId").value(TRACE))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("name", "quantity")));
    }

    @Test
    void malformedJsonReturns400WithoutParserDetails() throws Exception {
        MvcResult result = mvc.perform(post("/test/errors/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SHARED_MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.MALFORMED_DETAIL))
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContainIgnoringCase("jackson");
    }

    @Test
    void notFoundReturns404() throws Exception {
        mvc.perform(get("/test/errors/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHARED_RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Product 42 was not found."));
    }

    @Test
    void wrongMethodReturns405WithAllowHeader() throws Exception {
        mvc.perform(put("/test/errors/not-found"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET"))
                .andExpect(jsonPath("$.code").value("SHARED_METHOD_NOT_ALLOWED"));
    }

    @Test
    void stateConflictReturns409WithModuleCode() throws Exception {
        mvc.perform(get("/test/errors/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TEST_STOCK_CONFLICT"))
                .andExpect(jsonPath("$.title").value("Stock conflict"))
                .andExpect(jsonPath("$.detail").value("Only 3 units are available."));
    }

    @Test
    void bakeFlowExceptionWithFieldErrorsReturnsThemInErrors() throws Exception {
        mvc.perform(get("/test/errors/fields"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Two fields are wrong."))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"))
                .andExpect(jsonPath("$.errors[1].message").value("must not contain your username"));
    }

    @Test
    void optimisticLockFailureAndStaleVersionReturnTheSame409() throws Exception {
        for (String path : new String[] {"/test/errors/optimistic-lock", "/test/errors/stale"}) {
            MvcResult result = mvc.perform(get(path).header(CorrelationId.HEADER, TRACE))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("SHARED_CONFLICT"))
                    .andExpect(jsonPath("$.detail").value(StaleVersionException.DETAIL))
                    .andReturn();
            assertThat(result.getResponse().getContentAsString()).doesNotContain("Secret");
        }
    }

    @Test
    void validationExceptionReturnsFieldErrors() throws Exception {
        mvc.perform(get("/test/errors/validation-exception"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SHARED_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.VALIDATION_DETAIL))
                .andExpect(jsonPath("$.errors[0].field").value("gstin"))
                .andExpect(jsonPath("$.errors[0].message").value("is not a valid Tamil Nadu GSTIN"));
    }

    @Test
    void dataIntegrityViolationReturns409WithoutAnySqlDetails() throws Exception {
        MvcResult result = mvc.perform(get("/test/errors/data-conflict").header(CorrelationId.HEADER, TRACE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SHARED_DATA_CONFLICT"))
                .andExpect(jsonPath("$.type").value("urn:bakeflow:problem:shared-data-conflict"))
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.DATA_CONFLICT_DETAIL))
                .andExpect(jsonPath("$.traceId").value(TRACE))
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("karthik")
                .doesNotContain("Duplicate")
                .doesNotContain("staff_user")
                .doesNotContain("uk_")
                .doesNotContain("INSERT")
                .doesNotContain("SQL");
    }

    @Test
    void businessRuleViolationReturns422() throws Exception {
        mvc.perform(get("/test/errors/rule"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TEST_REFUND_WINDOW_EXPIRED"));
    }

    @Test
    void accessDeniedReturns403WithoutInternalReason() throws Exception {
        MvcResult result = mvc.perform(get("/test/errors/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHARED_FORBIDDEN"))
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("internal reason");
    }

    @Test
    void unexpectedErrorReturns500AndHidesDetails() throws Exception {
        MvcResult result = mvc.perform(get("/test/errors/boom").header(CorrelationId.HEADER, TRACE))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("SHARED_INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.INTERNAL_DETAIL))
                .andExpect(jsonPath("$.traceId").value(TRACE))
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("secret123")
                .doesNotContain("IllegalStateException")
                .doesNotContain("com.bakeflow.Internal")
                .doesNotContain("\tat ");
    }

    @Test
    void businessRuleExceptionRejectsNonBusinessStatus() {
        assertThatThrownBy(() -> new BusinessRuleException(SharedErrorCode.VALIDATION_FAILED, "x"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("409 or 422");
    }
}

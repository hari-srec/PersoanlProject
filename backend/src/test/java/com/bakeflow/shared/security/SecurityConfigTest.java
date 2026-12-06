package com.bakeflow.shared.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bakeflow.shared.web.CorrelationId;
import com.bakeflow.support.WebLayerTestConfig;
import com.bakeflow.system.api.SystemInfoController;
import com.bakeflow.system.application.SystemInfoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/** TEMPORARY security rules (until module 3.1): only listed paths are public, everything else is denied. */
@WebMvcTest(SystemInfoController.class)
@Import({WebLayerTestConfig.class, SystemInfoService.class})
class SecurityConfigTest {

    @Autowired
    MockMvc mvc;

    @Test
    void nonPermittedPathReturns401InStandardFormat() throws Exception {
        mvc.perform(get("/api/v1/products").header(CorrelationId.HEADER, "sec-test-0001"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(CorrelationId.HEADER, "sec-test-0001"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("SHARED_UNAUTHORIZED"))
                .andExpect(jsonPath("$.type").value("urn:bakeflow:problem:shared-unauthorized"))
                .andExpect(jsonPath("$.instance").value("/api/v1/products"))
                .andExpect(jsonPath("$.traceId").value("sec-test-0001"))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @WithMockUser
    void authenticatedUserIsStillDeniedWith403InStandardFormat() throws Exception {
        mvc.perform(get("/api/v1/products"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHARED_FORBIDDEN"));
    }

    @Test
    void permittedPathIsNotBlockedAndWrongMethodGives405() throws Exception {
        mvc.perform(get("/api/v1/system/info")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/system/info"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("SHARED_METHOD_NOT_ALLOWED"));
    }
}

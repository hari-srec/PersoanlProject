package com.bakeflow.system.api;

import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bakeflow.shared.web.CorrelationId;
import com.bakeflow.support.WebLayerTestConfig;
import com.bakeflow.system.application.SystemInfoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SystemInfoController.class)
@Import({WebLayerTestConfig.class, SystemInfoService.class})
class SystemInfoControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void returnsNameVersionAndUtcServerTimeWithoutLogin() throws Exception {
        mvc.perform(get("/api/v1/system/info"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.applicationName").value("bakeflow"))
                .andExpect(jsonPath("$.version").value(not(emptyOrNullString())))
                .andExpect(jsonPath("$.serverTime").value("2026-12-06T10:00:00Z"));
    }

    @Test
    void echoesCorrelationIdHeader() throws Exception {
        mvc.perform(get("/api/v1/system/info").header(CorrelationId.HEADER, "web-test-0001"))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationId.HEADER, "web-test-0001"));
    }
}

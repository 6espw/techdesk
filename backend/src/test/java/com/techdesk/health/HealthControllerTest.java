package com.techdesk.health;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.techdesk.auth.SecurityConfig;

/**
 * Web-layer slice test: starts only Spring MVC and this controller (no database,
 * no services). The service is replaced by a Mockito mock. The real security rules are
 * imported, so the tests also prove that the health check is public (no log-in needed).
 */
@WebMvcTest(HealthController.class)
@Import(SecurityConfig.class)
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @Test
    void returns200WithHealthDetailsWhenEverythingIsUp() throws Exception {
        when(healthService.checkHealth()).thenReturn(new HealthResponse(
                HealthStatus.UP, "techdesk-backend", "0.1.0-TEST", HealthStatus.UP, Instant.now()));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP"))
                .andExpect(jsonPath("$.application").value("techdesk-backend"))
                .andExpect(jsonPath("$.version").value("0.1.0-TEST"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void returns503WhenDatabaseIsDown() throws Exception {
        when(healthService.checkHealth()).thenReturn(new HealthResponse(
                HealthStatus.DOWN, "techdesk-backend", "0.1.0-TEST", HealthStatus.DOWN, Instant.now()));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.database").value("DOWN"));
    }
}

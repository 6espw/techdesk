package com.techdesk.dashboard;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.techdesk.TestUsers;
import com.techdesk.auth.SecurityConfig;
import com.techdesk.ticket.TicketStatus;
import com.techdesk.user.Role;

@WebMvcTest(DashboardController.class)
@Import(SecurityConfig.class)
class DashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DashboardService dashboardService;

    @Test
    void regularUserCannotSeeDashboard() throws Exception {
        mockMvc.perform(get("/api/dashboard").with(user(TestUsers.principal(10L, Role.USER))))
                .andExpect(status().isForbidden());
    }

    @Test
    void technicianSeesDashboard() throws Exception {
        when(dashboardService.getDashboard(null)).thenReturn(new DashboardResponse(
                Map.of(TicketStatus.OPEN, 3L), Map.of(), 1, 4.5, List.of(), Map.of(), List.of(),
                null, 3, 3, 0, "WEEK", List.of(), null));

        mockMvc.perform(get("/api/dashboard").with(user(TestUsers.principal(20L, Role.TECHNICIAN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketsByStatus.OPEN").value(3))
                .andExpect(jsonPath("$.averageResolutionHours").value(4.5));
    }
}

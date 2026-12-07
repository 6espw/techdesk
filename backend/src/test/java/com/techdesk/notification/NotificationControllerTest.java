package com.techdesk.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.techdesk.TestUsers;
import com.techdesk.auth.SecurityConfig;
import com.techdesk.common.PageResponse;
import com.techdesk.user.Role;

@WebMvcTest(NotificationController.class)
@Import(SecurityConfig.class)
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationAdminService adminService;

    @Test
    void technicianCannotSeeNotificationHistory() throws Exception {
        mockMvc.perform(get("/api/notifications").with(user(TestUsers.principal(20L, Role.TECHNICIAN))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminService);
    }

    @Test
    void administratorSeesHistoryFilteredByStatus() throws Exception {
        when(adminService.findHistory(eq(EmailStatus.FAILED), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/notifications").param("status", "FAILED")
                        .with(user(TestUsers.principal(30L, Role.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void userCannotSendTestEmail() throws Exception {
        mockMvc.perform(post("/api/notifications/test").with(csrf()).with(user(TestUsers.principal(10L, Role.USER)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"recipient\":\"tester@example.edu\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminService);
    }

    @Test
    void testEmailRequiresValidAddress() throws Exception {
        mockMvc.perform(post("/api/notifications/test").with(csrf()).with(user(TestUsers.principal(30L, Role.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"recipient\":\"not-an-address\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.recipient").exists());
    }

    @Test
    void administratorCanSendTestEmail() throws Exception {
        when(adminService.sendTestEmail(eq("tester@example.edu"), any())).thenReturn(new EmailNotificationResponse(
                1L, NotificationType.TEST, EmailStatus.ACCEPTED, "tester@example.edu", "[TechDesk Test] Test e-mail",
                null, null, 1, null, Instant.now(), Instant.now()));

        mockMvc.perform(post("/api/notifications/test").with(csrf()).with(user(TestUsers.principal(30L, Role.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"recipient\":\"tester@example.edu\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }
}

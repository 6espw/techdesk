package com.techdesk.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.techdesk.TestUsers;
import com.techdesk.auth.SecurityConfig;
import com.techdesk.common.PageResponse;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.user.Role;

@WebMvcTest(InboxController.class)
@Import(SecurityConfig.class)
class InboxControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InAppNotificationService service;

    @Test
    void anonymousRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/inbox")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void listUsesTheLoggedInUserOnly() throws Exception {
        when(service.findMine(eq(10L), eq(true), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/inbox").param("unread", "true").with(user(TestUsers.principal(10L, Role.USER))))
                .andExpect(status().isOk());
        verify(service).findMine(eq(10L), eq(true), any());
    }

    @Test
    void unreadCountIsReturned() throws Exception {
        when(service.countUnread(10L)).thenReturn(3L);

        mockMvc.perform(get("/api/inbox/unread-count").with(user(TestUsers.principal(10L, Role.USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unread").value(3));
    }

    @Test
    void foreignNotificationAnswersNotFound() throws Exception {
        when(service.markRead(99L, 10L)).thenThrow(new ResourceNotFoundException("Notification", 99L));

        mockMvc.perform(put("/api/inbox/99/read").with(csrf()).with(user(TestUsers.principal(10L, Role.USER))))
                .andExpect(status().isNotFound());
    }

    @Test
    void markAllReadRequiresCsrfToken() throws Exception {
        mockMvc.perform(put("/api/inbox/read-all").with(user(TestUsers.principal(10L, Role.USER))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
}

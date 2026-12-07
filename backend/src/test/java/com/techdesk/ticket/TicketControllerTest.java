package com.techdesk.ticket;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.auth.SecurityConfig;
import com.techdesk.common.PageResponse;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.user.Role;
import com.techdesk.user.UserSummary;

/**
 * Checks the HTTP contract and the role rules of the ticket endpoints. The services are mocked;
 * their ownership rules are tested in {@link TicketServiceTest} and {@link TicketCommentServiceTest}.
 */
@WebMvcTest(TicketController.class)
@Import(SecurityConfig.class)
class TicketControllerTest {

    private final AuthenticatedUser regularUser = TestUsers.principal(10L, Role.USER);
    private final AuthenticatedUser technician = TestUsers.principal(20L, Role.TECHNICIAN);
    private final AuthenticatedUser admin = TestUsers.principal(30L, Role.ADMIN);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketService ticketService;

    @MockitoBean
    private TicketCommentService commentService;

    @Test
    void requestWithoutLoginIsRejected() throws Exception {
        mockMvc.perform(get("/api/tickets"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void regularUserCanListTicketsAndServiceReceivesTheCurrentUser() throws Exception {
        when(ticketService.findTickets(any(), any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/tickets").param("status", "OPEN").with(user(regularUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        verify(ticketService).findTickets(
                argThat(filter -> filter.status() == TicketStatus.OPEN),
                any(),
                argThat(current -> current.getId().equals(10L)));
    }

    @Test
    void foreignTicketReturns404() throws Exception {
        when(ticketService.getTicket(eq(99L), any())).thenThrow(new ResourceNotFoundException("Ticket", 99L));

        mockMvc.perform(get("/api/tickets/99").with(user(regularUser)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Ticket 99 was not found"));
    }

    @Test
    void createTicketValidatesRequestBody() throws Exception {
        mockMvc.perform(post("/api/tickets").with(csrf()).with(user(regularUser))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.categoryId").exists());
    }

    @Test
    void writeRequestWithoutCsrfTokenIsRejected() throws Exception {
        mockMvc.perform(post("/api/tickets").with(user(regularUser))
                        .contentType(MediaType.APPLICATION_JSON).content(validCreateBody()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(ticketService);
    }

    @Test
    void regularUserCanCreateTicket() throws Exception {
        when(ticketService.createTicket(any(), any())).thenReturn(sampleTicket(TicketStatus.OPEN));

        mockMvc.perform(post("/api/tickets").with(csrf()).with(user(regularUser))
                        .contentType(MediaType.APPLICATION_JSON).content(validCreateBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void regularUserCannotChangeStatus() throws Exception {
        mockMvc.perform(put("/api/tickets/1/status").with(csrf()).with(user(regularUser))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"RESOLVED\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(ticketService);
    }

    @Test
    void technicianCanChangeStatus() throws Exception {
        when(ticketService.changeStatus(eq(1L), eq(TicketStatus.RESOLVED), any()))
                .thenReturn(sampleTicket(TicketStatus.RESOLVED));

        mockMvc.perform(put("/api/tickets/1/status").with(csrf()).with(user(technician))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"RESOLVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test
    void regularUserCannotAssignTicket() throws Exception {
        mockMvc.perform(put("/api/tickets/1/assignee").with(csrf()).with(user(regularUser))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assigneeId\": 10}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyAdministratorCanDeleteTicket() throws Exception {
        mockMvc.perform(delete("/api/tickets/1").with(csrf()).with(user(technician)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/tickets/1").with(csrf()).with(user(admin)))
                .andExpect(status().isNoContent());
        verify(ticketService).deleteTicket(1L);
    }

    @Test
    void regularUserCanCommentOnTicket() throws Exception {
        when(commentService.addComment(eq(1L), any(), any())).thenReturn(new TicketCommentResponse(
                5L, new UserSummary(10L, "User 10", "user10@example.com"), "Still broken", false, Instant.now()));

        mockMvc.perform(post("/api/tickets/1/comments").with(csrf()).with(user(regularUser))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\": \"Still broken\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.internal").value(false));
    }

    private static String validCreateBody() {
        return """
                {"title": "Printer jam", "description": "Paper jam on floor 2",
                 "priority": "MEDIUM", "categoryId": 5}
                """;
    }

    private static TicketResponse sampleTicket(TicketStatus status) {
        return new TicketResponse(1L, "Printer jam", "Paper jam on floor 2", status, TicketPriority.MEDIUM,
                new TicketCategoryResponse(5L, "Printing", null, true),
                new UserSummary(10L, "User 10", "user10@example.com"), null, null,
                0L, Instant.now(), Instant.now(), null, null);
    }
}

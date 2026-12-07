package com.techdesk.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.techdesk.common.ConflictException;
import com.techdesk.common.PageResponse;

@WebMvcTest(UserController.class)
@Import(SecurityConfig.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void technicianCannotListUsers() throws Exception {
        mockMvc.perform(get("/api/users").with(user(TestUsers.principal(20L, Role.TECHNICIAN))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    void administratorCanListUsers() throws Exception {
        when(userService.findUsers(any(), any(), any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/users").with(user(TestUsers.principal(30L, Role.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void technicianCanListAssignableUsers() throws Exception {
        when(userService.findAssignableUsers()).thenReturn(List.of(new UserSummary(20L, "Sam", "sam@example.com")));

        mockMvc.perform(get("/api/users/assignable").with(user(TestUsers.principal(20L, Role.TECHNICIAN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullName").value("Sam"));
    }

    @Test
    void createUserValidatesEmailAndPassword() throws Exception {
        mockMvc.perform(post("/api/users").with(csrf()).with(user(TestUsers.principal(30L, Role.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "not-an-email", "fullName": "New User", "role": "USER", "password": "short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void updateUserPassesCurrentAdministratorId() throws Exception {
        when(userService.updateUser(eq(5L), any(), eq(30L))).thenReturn(
                new UserResponse(5L, "user5@example.com", "Renamed", Role.TECHNICIAN, null, true, null, null));

        mockMvc.perform(put("/api/users/5").with(csrf()).with(user(TestUsers.principal(30L, Role.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "Renamed", "role": "TECHNICIAN", "active": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TECHNICIAN"));
    }

    @Test
    void technicianCannotDeleteUsers() throws Exception {
        mockMvc.perform(delete("/api/users/5").with(csrf()).with(user(TestUsers.principal(20L, Role.TECHNICIAN))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    void administratorDeletesUser() throws Exception {
        mockMvc.perform(delete("/api/users/5").with(csrf()).with(user(TestUsers.principal(30L, Role.ADMIN))))
                .andExpect(status().isNoContent());
        verify(userService).deleteUser(5L, 30L);
    }

    @Test
    void linkedUserDeletionReturnsConflict() throws Exception {
        org.mockito.Mockito.doThrow(new ConflictException("Deactivate the account instead."))
                .when(userService).deleteUser(5L, 30L);

        mockMvc.perform(delete("/api/users/5").with(csrf()).with(user(TestUsers.principal(30L, Role.ADMIN))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Deactivate the account instead."));
    }
}

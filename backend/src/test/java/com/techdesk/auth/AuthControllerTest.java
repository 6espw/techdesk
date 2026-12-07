package com.techdesk.auth;

import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.techdesk.TestUsers;
import com.techdesk.user.Role;
import com.techdesk.user.UserResponse;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    private static final String LOGIN_BODY = """
            {"email": "admin@example.com", "password": "correct-password"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private LoginThrottle loginThrottle;

    @MockitoBean
    private UserSessionService userSessionService;

    @Test
    void loginStoresAuthenticatedUserInSession() throws Exception {
        AuthenticatedUser principal = TestUsers.principal(1L, Role.ADMIN);
        when(authService.authenticate(any())).thenReturn(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        when(authService.getCurrentUser(1L)).thenReturn(
                new UserResponse(1L, "admin@example.com", "Admin", Role.ADMIN, null, true, null, null));

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@example.com"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(request().sessionAttribute(
                        HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, notNullValue()));
    }

    @Test
    void loginWithWrongPasswordReturns401WithGenericMessage() throws Exception {
        when(authService.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid e-mail or password."));
    }

    @Test
    void loginWithoutCsrfTokenIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isForbidden());
    }

    /**
     * Only checks that the endpoint is public. MockMvc's security support replaces the cookie
     * token repository with a session-based test repository, so the XSRF-TOKEN cookie itself
     * can only be observed against the running application.
     */
    @Test
    void csrfEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isNoContent());
    }

    @Test
    void currentUserRequiresLogin() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void currentUserIsReturnedWhenLoggedIn() throws Exception {
        when(authService.getCurrentUser(5L)).thenReturn(
                new UserResponse(5L, "user5@example.com", "User 5", Role.USER, null, true, null, null));

        mockMvc.perform(get("/api/auth/me").with(user(TestUsers.principal(5L, Role.USER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5));
    }

    @Test
    void changePasswordValidatesNewPasswordLength() throws Exception {
        mockMvc.perform(put("/api/auth/me/password").with(csrf()).with(user(TestUsers.principal(5L, Role.USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "old-password", "newPassword": "short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").exists());
    }

    @Test
    void failedLoginIsCountedByTheThrottle() throws Exception {
        when(authService.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isUnauthorized());

        verify(loginThrottle).recordFailure(anyString(), anyString());
        verify(loginThrottle, never()).recordSuccess(anyString());
    }

    @Test
    void throttledLoginReturns429WithoutCheckingThePassword() throws Exception {
        doThrow(new LoginThrottledException(java.time.Duration.ofMinutes(10)))
                .when(loginThrottle).checkAllowed(anyString(), anyString());

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isTooManyRequests())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Retry-After", "600"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Too many failed sign-in attempts")));

        verify(authService, never()).authenticate(any());
    }

    @Test
    void ownPasswordChangeEndsOtherSessions() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/auth/me/password")
                        .with(csrf()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user(TestUsers.principal(5L, Role.USER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"old-password-1\",\"newPassword\":\"new-password-1\"}"))
                .andExpect(status().isNoContent());

        verify(userSessionService).expireSessions(eq(5L), any());
    }
}

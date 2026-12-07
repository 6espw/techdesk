package com.techdesk.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.techdesk.user.UserResponse;

/**
 * Log-in, current user and password change. Log-out ({@code POST /api/auth/logout}) is
 * handled by Spring Security itself (see {@link SecurityConfig}).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    private final SessionRegistry sessionRegistry;
    private final LoginThrottle loginThrottle;
    private final UserSessionService userSessionService;

    public AuthController(AuthService authService, SessionRegistry sessionRegistry, LoginThrottle loginThrottle,
                          UserSessionService userSessionService) {
        this.authService = authService;
        this.sessionRegistry = sessionRegistry;
        this.loginThrottle = loginThrottle;
        this.userSessionService = userSessionService;
    }

    /**
     * The frontend calls this once at start-up. Reading the token makes Spring Security send
     * the {@code XSRF-TOKEN} cookie, which the frontend then returns as a header.
     */
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void csrf(CsrfToken csrfToken) {
        csrfToken.getToken();
    }

    @PostMapping("/login")
    public UserResponse login(@Valid @RequestBody LoginRequest request,
                              HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        // Temporary blocking after repeated failures (same answer for existing and unknown e-mails).
        loginThrottle.checkAllowed(request.email(), httpRequest.getRemoteAddr());
        Authentication authentication;
        try {
            authentication = authService.authenticate(request);
        } catch (AuthenticationException e) {
            loginThrottle.recordFailure(request.email(), httpRequest.getRemoteAddr());
            throw e;
        }
        loginThrottle.recordSuccess(request.email());

        // Session fixation protection: never reuse a session id that existed before log-in.
        if (httpRequest.getSession(false) != null) {
            httpRequest.changeSessionId();
        }

        // Store the authenticated user in the HTTP session for the following requests.
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        // Registered so the session can be ended if the account is deactivated or deleted.
        sessionRegistry.registerNewSession(httpRequest.getSession().getId(), user);
        return authService.getCurrentUser(user.getId());
    }

    @GetMapping("/me")
    public UserResponse currentUser(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return authService.getCurrentUser(currentUser.getId());
    }

    /** Changes the own password and signs out all other sessions of this user (this one stays valid). */
    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AuthenticatedUser currentUser,
                               @Valid @RequestBody ChangePasswordRequest request,
                               HttpServletRequest httpRequest) {
        authService.changePassword(currentUser.getId(), request);
        var session = httpRequest.getSession(false);
        userSessionService.expireSessions(currentUser.getId(), session == null ? null : session.getId());
    }
}

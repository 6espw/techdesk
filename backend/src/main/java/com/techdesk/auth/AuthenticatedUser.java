package com.techdesk.auth;

import java.io.Serial;
import java.util.Collection;
import java.util.List;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.techdesk.user.Role;
import com.techdesk.user.User;

/**
 * The logged-in user as Spring Security sees it. Stored in the HTTP session after log-in
 * and injected into controllers with {@code @AuthenticationPrincipal}.
 *
 * <p>It is a snapshot taken at log-in time: if an administrator changes the role of a
 * logged-in user, the change applies after that user logs in again.
 */
public class AuthenticatedUser implements UserDetails, CredentialsContainer {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String email;
    private String passwordHash;
    private final String fullName;
    private final Role role;
    private final boolean active;

    public AuthenticatedUser(Long id, String email, String passwordHash, String fullName, Role role, boolean active) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.active = active;
    }

    public static AuthenticatedUser from(User user) {
        return new AuthenticatedUser(user.getId(), user.getEmail(), user.getPasswordHash(),
                user.getFullName(), user.getRole(), user.isActive());
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    /** Technicians and administrators. */
    public boolean isStaff() {
        return role.isStaff();
    }

    /** Spring Security role names use the "ROLE_" prefix, checked with hasRole('ADMIN'). */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    /** Deactivated accounts cannot log in. */
    @Override
    public boolean isEnabled() {
        return active;
    }

    /** Called by Spring Security after log-in, so the hash is not kept in the session. */
    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }
}

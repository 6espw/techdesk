package com.techdesk.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;

import com.techdesk.TestUsers;
import com.techdesk.user.Role;
import com.techdesk.user.UserEvents;

class UserSessionServiceTest {

    private final SessionRegistry registry = new SessionRegistryImpl();
    private final UserSessionService service = new UserSessionService(registry);

    @Test
    void revokedUserLosesAllSessionsOthersKeepTheirs() {
        registry.registerNewSession("laptop", TestUsers.principal(5L, Role.USER));
        registry.registerNewSession("phone", TestUsers.principal(5L, Role.USER));
        registry.registerNewSession("other", TestUsers.principal(6L, Role.USER));

        service.on(new UserEvents.AccessRevoked(5L));

        assertThat(registry.getSessionInformation("laptop").isExpired()).isTrue();
        assertThat(registry.getSessionInformation("phone").isExpired()).isTrue();
        assertThat(registry.getSessionInformation("other").isExpired()).isFalse();
    }

    @Test
    void ownPasswordChangeKeepsTheCurrentSessionOnly() {
        registry.registerNewSession("current", TestUsers.principal(5L, Role.USER));
        registry.registerNewSession("old-laptop", TestUsers.principal(5L, Role.USER));

        int expired = service.expireSessions(5L, "current");

        assertThat(expired).isEqualTo(1);
        assertThat(registry.getSessionInformation("current").isExpired()).isFalse();
        assertThat(registry.getSessionInformation("old-laptop").isExpired()).isTrue();
    }
}

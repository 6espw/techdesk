package com.techdesk.auth;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import com.techdesk.user.UserEvents;

/**
 * Ends all sessions of a user whose access was revoked (account deactivated or deleted, role
 * changed, password reset by an administrator).
 * Runs after the database commit; the user's next request is answered with 401.
 */
@Service
public class UserSessionService {

    private final SessionRegistry sessionRegistry;

    public UserSessionService(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    @TransactionalEventListener
    public void on(UserEvents.AccessRevoked event) {
        expireSessions(event.userId());
    }

    /** @return the number of sessions that were ended */
    public int expireSessions(Long userId) {
        return expireSessions(userId, null);
    }

    /**
     * Ends all sessions of the user except {@code keepSessionId} (e.g. the session that just
     * changed its own password).
     *
     * @return the number of sessions that were ended
     */
    public int expireSessions(Long userId, String keepSessionId) {
        int expired = 0;
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (principal instanceof AuthenticatedUser user && user.getId().equals(userId)) {
                for (SessionInformation session : sessionRegistry.getAllSessions(principal, false)) {
                    if (!session.getSessionId().equals(keepSessionId)) {
                        session.expireNow();
                        expired++;
                    }
                }
            }
        }
        return expired;
    }
}

package com.techdesk.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.techdesk.common.TextNormalizer;

/**
 * Temporary login throttling against password guessing.
 *
 * <p>Failed logins are counted per e-mail address and per client address within a time window.
 * When a limit is reached, further attempts are refused (HTTP 429) until the block expires.
 * Rules:
 * <ul>
 *   <li>unknown and existing e-mail addresses are treated identically (no account enumeration);</li>
 *   <li>blocks always expire, so an attacker cannot lock an account permanently;</li>
 *   <li>a successful login clears the counter of that account.</li>
 * </ul>
 * Counters live in memory (one application instance); they are lost on restart, which is acceptable.
 */
@Component
public class LoginThrottle {

    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int maxFailuresPerAccount;
    private final int maxFailuresPerClient;
    private final Duration window;
    private final Duration blockDuration;

    @Autowired
    public LoginThrottle(@Value("${techdesk.security.login.max-failures-per-account:5}") int maxFailuresPerAccount,
                         @Value("${techdesk.security.login.max-failures-per-client:50}") int maxFailuresPerClient,
                         @Value("${techdesk.security.login.window:15m}") Duration window,
                         @Value("${techdesk.security.login.block-duration:15m}") Duration blockDuration) {
        this(Clock.systemUTC(), maxFailuresPerAccount, maxFailuresPerClient, window, blockDuration);
    }

    LoginThrottle(Clock clock, int maxFailuresPerAccount, int maxFailuresPerClient, Duration window, Duration blockDuration) {
        this.clock = clock;
        this.maxFailuresPerAccount = maxFailuresPerAccount;
        this.maxFailuresPerClient = maxFailuresPerClient;
        this.window = window;
        this.blockDuration = blockDuration;
    }

    /** @throws LoginThrottledException while the account or the client is temporarily blocked */
    public void checkAllowed(String email, String clientAddress) {
        Instant now = clock.instant();
        Duration wait = maxWait(now, accountKey(email), clientKey(clientAddress));
        if (wait != null) {
            throw new LoginThrottledException(wait);
        }
    }

    public void recordFailure(String email, String clientAddress) {
        Instant now = clock.instant();
        register(accountKey(email), maxFailuresPerAccount, now);
        register(clientKey(clientAddress), maxFailuresPerClient, now);
        if (attempts.size() > CLEANUP_THRESHOLD) {
            attempts.values().removeIf(entry -> entry.isExpired(now, window));
        }
    }

    public void recordSuccess(String email) {
        attempts.remove(accountKey(email));
    }

    private void register(String key, int limit, Instant now) {
        attempts.compute(key, (k, current) -> {
            Attempts base = current == null || current.isExpired(now, window) ? new Attempts(0, now, null) : current;
            int failures = base.failures() + 1;
            Instant blockedUntil = failures >= limit ? now.plus(blockDuration) : base.blockedUntil();
            return new Attempts(failures, base.windowStart(), blockedUntil);
        });
    }

    private Duration maxWait(Instant now, String... keys) {
        Duration longest = null;
        for (String key : keys) {
            Attempts entry = attempts.get(key);
            if (entry != null && entry.blockedUntil() != null && now.isBefore(entry.blockedUntil())) {
                Duration wait = Duration.between(now, entry.blockedUntil());
                longest = longest == null || wait.compareTo(longest) > 0 ? wait : longest;
            }
        }
        return longest;
    }

    private static String accountKey(String email) {
        return "account:" + TextNormalizer.normalizeEmail(email == null ? "" : email);
    }

    private static String clientKey(String clientAddress) {
        return "client:" + clientAddress;
    }

    /** Failures since {@code windowStart}; {@code blockedUntil} is set once the limit was reached. */
    private record Attempts(int failures, Instant windowStart, Instant blockedUntil) {

        boolean isExpired(Instant now, Duration window) {
            boolean windowOver = now.isAfter(windowStart.plus(window));
            boolean blockOver = blockedUntil == null || !now.isBefore(blockedUntil);
            return windowOver && blockOver;
        }
    }
}

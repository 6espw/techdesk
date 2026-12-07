package com.techdesk.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class LoginThrottleTest {

    /** A clock the test can move forward. */
    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-11-28T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }

    private final TestClock clock = new TestClock();
    private final LoginThrottle throttle = new LoginThrottle(clock, 3, 10, Duration.ofMinutes(15), Duration.ofMinutes(15));

    private void fail(String email, String client, int times) {
        for (int i = 0; i < times; i++) {
            throttle.recordFailure(email, client);
        }
    }

    @Test
    void blocksAccountAfterConfiguredFailures() {
        fail("admin@example.com", "10.0.0.1", 2);
        assertThatCode(() -> throttle.checkAllowed("admin@example.com", "10.0.0.1")).doesNotThrowAnyException();

        fail("admin@example.com", "10.0.0.1", 1);
        assertThatThrownBy(() -> throttle.checkAllowed(" Admin@Example.com ", "10.0.0.2"))
                .isInstanceOf(LoginThrottledException.class)
                .hasMessageContaining("Too many failed sign-in attempts");
    }

    @Test
    void unknownAndExistingAccountsAreTreatedTheSame() {
        fail("nobody@example.com", "10.0.0.1", 3);

        assertThatThrownBy(() -> throttle.checkAllowed("nobody@example.com", "10.0.0.3"))
                .isInstanceOf(LoginThrottledException.class);
    }

    @Test
    void blockExpiresAutomatically() {
        fail("admin@example.com", "10.0.0.1", 3);
        clock.advance(Duration.ofMinutes(16));

        assertThatCode(() -> throttle.checkAllowed("admin@example.com", "10.0.0.1")).doesNotThrowAnyException();
    }

    @Test
    void failuresOutsideTheWindowDoNotAddUp() {
        fail("admin@example.com", "10.0.0.1", 2);
        clock.advance(Duration.ofMinutes(20));
        fail("admin@example.com", "10.0.0.1", 2);

        assertThatCode(() -> throttle.checkAllowed("admin@example.com", "10.0.0.1")).doesNotThrowAnyException();
    }

    @Test
    void successfulLoginClearsAccountCounter() {
        fail("admin@example.com", "10.0.0.1", 2);
        throttle.recordSuccess("admin@example.com");
        fail("admin@example.com", "10.0.0.1", 2);

        assertThatCode(() -> throttle.checkAllowed("admin@example.com", "10.0.0.1")).doesNotThrowAnyException();
    }

    @Test
    void clientIsBlockedWhenGuessingManyAccounts() {
        for (int i = 0; i < 10; i++) {
            throttle.recordFailure("user" + i + "@example.com", "10.0.0.9");
        }

        assertThatThrownBy(() -> throttle.checkAllowed("someone-else@example.com", "10.0.0.9"))
                .isInstanceOf(LoginThrottledException.class);
    }
}

package sogang.cnu.backend.auth;

import org.junit.jupiter.api.Test;
import sogang.cnu.backend.common.exception.TooManyRequestsException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptLimiterTest {

    private static final Instant START = Instant.parse("2026-12-04T00:00:00Z");

    private static class MutableClock extends Clock {
        private Instant now = START;

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

    private void fail(String username, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(username);
        }
    }

    @Test
    void allowsLoginBelowTheFailureLimit() {
        fail("member", LoginAttemptLimiter.MAX_FAILURES - 1);

        assertThatCode(() -> limiter.checkAllowed("member")).doesNotThrowAnyException();
    }

    @Test
    void blocksLoginAfterTooManyFailures() {
        fail("member", LoginAttemptLimiter.MAX_FAILURES);

        assertThatThrownBy(() -> limiter.checkAllowed("member"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void countsUsernamesCaseInsensitively() {
        fail("Member", LoginAttemptLimiter.MAX_FAILURES);

        assertThatThrownBy(() -> limiter.checkAllowed(" member "))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void doesNotAffectOtherUsernames() {
        fail("member", LoginAttemptLimiter.MAX_FAILURES);

        assertThatCode(() -> limiter.checkAllowed("other")).doesNotThrowAnyException();
    }

    @Test
    void unblocksAfterTheWindowPasses() {
        fail("member", LoginAttemptLimiter.MAX_FAILURES);
        clock.advance(LoginAttemptLimiter.WINDOW);

        assertThatCode(() -> limiter.checkAllowed("member")).doesNotThrowAnyException();
    }

    @Test
    void successResetsTheFailureCount() {
        fail("member", LoginAttemptLimiter.MAX_FAILURES - 1);
        limiter.recordSuccess("member");
        fail("member", LoginAttemptLimiter.MAX_FAILURES - 1);

        assertThatCode(() -> limiter.checkAllowed("member")).doesNotThrowAnyException();
    }
}

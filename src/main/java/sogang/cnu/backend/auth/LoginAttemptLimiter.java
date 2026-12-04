package sogang.cnu.backend.auth;

import org.springframework.stereotype.Component;
import sogang.cnu.backend.common.exception.TooManyRequestsException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 아이디별 로그인 실패 횟수를 세어 비밀번호 대입을 막는다.
 * nginx의 IP별 제한은 여러 IP로 나눠 시도하면 우회되므로, 계정 단위 제한을 함께 둔다.
 * 백엔드가 한 대라 메모리에만 보관한다(재시작하면 초기화된다).
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 10;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int CLEANUP_THRESHOLD = 10_000;

    private record Attempts(int failures, Instant windowStart) {}

    private final ConcurrentHashMap<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    /** 최근 {@link #WINDOW} 안에 {@link #MAX_FAILURES}번 이상 틀렸으면 비밀번호 확인 전에 거절한다. */
    public void checkAllowed(String username) {
        Attempts current = attempts.get(key(username));
        if (current != null && !isExpired(current) && current.failures() >= MAX_FAILURES) {
            throw new TooManyRequestsException("로그인 시도가 너무 많습니다. 15분 후 다시 시도해주세요.");
        }
    }

    public void recordFailure(String username) {
        if (attempts.size() > CLEANUP_THRESHOLD) {
            attempts.values().removeIf(this::isExpired);
        }
        attempts.compute(key(username), (k, current) ->
                current == null || isExpired(current)
                        ? new Attempts(1, clock.instant())
                        : new Attempts(current.failures() + 1, current.windowStart()));
    }

    public void recordSuccess(String username) {
        attempts.remove(key(username));
    }

    private boolean isExpired(Attempts attempts) {
        return !clock.instant().isBefore(attempts.windowStart().plus(WINDOW));
    }

    private static String key(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}

package sogang.cnu.backend.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import sogang.cnu.backend.auth.dto.AuthResult;
import sogang.cnu.backend.auth.dto.LoginRequestDto;
import sogang.cnu.backend.auth.dto.PasswordUpdateRequestDto;
import sogang.cnu.backend.common.exception.UnauthorizedException;
import sogang.cnu.backend.security.JwtTokenProvider;
import sogang.cnu.backend.security.SessionValidator;
import sogang.cnu.backend.user.MemberStatus;
import sogang.cnu.backend.user.User;
import sogang.cnu.backend.user.UserRepository;
import sogang.cnu.backend.user_role.UserRoleRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

/**
 * 토큰 버전·세션 폐기·최대 수명 규칙을 실제 JWT 서명으로 확인한다.
 * 저장소는 메모리 대역(mock)으로 바꾼다.
 */
class SessionInvalidationTest {

    private static final String RAW_PASSWORD = "current-password";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserRoleRepository userRoleRepository = mock(UserRoleRepository.class);
    private final RevokedSessionRepository revokedSessionRepository = mock(RevokedSessionRepository.class);
    private final Set<UUID> revokedSessions = new HashSet<>();

    private JwtTokenProvider jwtTokenProvider;
    private AuthService authService;
    private SessionValidator sessionValidator;
    private User user;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider();
        byte[] key = new byte[64];
        new java.security.SecureRandom().nextBytes(key);
        ReflectionTestUtils.setField(jwtTokenProvider, "secretKey", Base64.getEncoder().encodeToString(key));
        ReflectionTestUtils.setField(jwtTokenProvider, "accessTokenExpireTime", 3_600_000L);
        ReflectionTestUtils.setField(jwtTokenProvider, "refreshTokenExpireTime", 14_400_000L);
        jwtTokenProvider.init();

        user = User.builder()
                .id(UUID.randomUUID())
                .name("Member")
                .username("member")
                .studentId("20261234")
                .password(passwordEncoder.encode(RAW_PASSWORD))
                .build();

        lenient().when(userRepository.findById(user.getId())).thenAnswer(inv -> Optional.of(user));
        lenient().when(userRepository.findByUsername("member")).thenAnswer(inv -> Optional.of(user));
        lenient().when(userRepository.findActiveTokenVersion(eq(user.getId()), eq(MemberStatus.REMOVED)))
                .thenAnswer(inv -> user.getMemberStatus() == MemberStatus.REMOVED
                        ? Optional.empty()
                        : Optional.of(user.currentTokenVersion()));
        lenient().when(userRoleRepository.findByUserId(any())).thenReturn(List.of());
        lenient().when(revokedSessionRepository.existsById(any()))
                .thenAnswer(inv -> revokedSessions.contains(inv.<UUID>getArgument(0)));
        lenient().when(revokedSessionRepository.save(any())).thenAnswer(inv -> {
            RevokedSession session = inv.getArgument(0);
            revokedSessions.add(session.getSessionId());
            return session;
        });

        authService = new AuthService(
                userRepository, userRoleRepository, passwordEncoder, jwtTokenProvider,
                null, null, null, new LoginAttemptLimiter(), revokedSessionRepository);
        ReflectionTestUtils.setField(authService, "sessionMaxLifetimeMs", Duration.ofDays(7).toMillis());
        sessionValidator = new SessionValidator(jwtTokenProvider, userRepository, revokedSessionRepository);
    }

    private AuthResult login() {
        LoginRequestDto dto = new LoginRequestDto();
        dto.setUsername("member");
        dto.setPassword(RAW_PASSWORD);
        return authService.login(dto);
    }

    @Test
    void refreshKeepsTheSameSessionAndAuthTime() {
        AuthResult first = login();

        AuthResult refreshed = authService.refreshToken(first.refreshToken());

        assertThat(jwtTokenProvider.getSessionId(refreshed.refreshToken()))
                .isEqualTo(jwtTokenProvider.getSessionId(first.refreshToken()));
        assertThat(jwtTokenProvider.getAuthTime(refreshed.refreshToken()))
                .isEqualTo(jwtTokenProvider.getAuthTime(first.refreshToken()));
        assertThat(sessionValidator.isCurrent(refreshed.accessToken())).isTrue();
    }

    @Test
    void logoutRevokesBothRefreshAndAccessTokensOfThatSession() {
        AuthResult session = login();
        AuthResult otherDevice = login();

        authService.logout(session.refreshToken());

        assertThatThrownBy(() -> authService.refreshToken(session.refreshToken()))
                .isInstanceOf(UnauthorizedException.class);
        assertThat(sessionValidator.isCurrent(session.accessToken())).isFalse();
        // 다른 기기의 로그인은 그대로 유지된다.
        assertThat(sessionValidator.isCurrent(otherDevice.accessToken())).isTrue();
        assertThat(authService.refreshToken(otherDevice.refreshToken())).isNotNull();
    }

    @Test
    void passwordChangeEndsOtherSessionsButReturnsAWorkingOne() {
        AuthResult oldSession = login();

        AuthResult newSession = authService.updatePassword(user.getId(), passwordChange(RAW_PASSWORD, "new-password-123"));

        assertThat(sessionValidator.isCurrent(oldSession.accessToken())).isFalse();
        assertThatThrownBy(() -> authService.refreshToken(oldSession.refreshToken()))
                .isInstanceOf(UnauthorizedException.class);
        assertThat(sessionValidator.isCurrent(newSession.accessToken())).isTrue();
        assertThat(authService.refreshToken(newSession.refreshToken())).isNotNull();
    }

    @Test
    void roleChangeOrRemovalEndsAllSessions() {
        AuthResult session = login();

        user.invalidateSessions();

        assertThat(sessionValidator.isCurrent(session.accessToken())).isFalse();
        assertThatThrownBy(() -> authService.refreshToken(session.refreshToken()))
                .isInstanceOf(UnauthorizedException.class);

        AuthResult afterRelogin = login();
        user.markRemoved();
        assertThat(sessionValidator.isCurrent(afterRelogin.accessToken())).isFalse();
    }

    @Test
    void refreshIsRejectedAfterTheMaxSessionLifetime() {
        Instant eightDaysAgo = Instant.now().minus(Duration.ofDays(8));
        String oldRefresh = jwtTokenProvider.generateRefreshToken(
                user.getId(), user.currentTokenVersion(), UUID.randomUUID(), eightDaysAgo);

        assertThatThrownBy(() -> authService.refreshToken(oldRefresh))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void tokensWithoutSessionClaimsAreRejected() {
        String legacyApplicationStyleToken = jwtTokenProvider.generateApplicationToken(user.getId());

        assertThat(sessionValidator.isCurrent(legacyApplicationStyleToken)).isFalse();
        assertThatThrownBy(() -> authService.refreshToken(legacyApplicationStyleToken))
                .isInstanceOf(UnauthorizedException.class);
    }

    private static PasswordUpdateRequestDto passwordChange(String current, String next) {
        return PasswordUpdateRequestDto.builder()
                .currentPassword(current)
                .newPassword(next)
                .build();
    }
}

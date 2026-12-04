package sogang.cnu.backend.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sogang.cnu.backend.auth.RevokedSessionRepository;
import sogang.cnu.backend.user.MemberStatus;
import sogang.cnu.backend.user.UserRepository;

import java.util.Objects;
import java.util.UUID;

/**
 * 서명이 유효한 토큰이라도 지금 쓸 수 있는 세션인지 DB 기준으로 확인한다.
 * - 회원이 탈퇴하지 않았고
 * - 토큰 버전이 회원의 현재 버전과 같고(비밀번호·권한 변경 전에 발급된 토큰 차단)
 * - 로그아웃한 세션이 아니어야 한다.
 */
@Component
@RequiredArgsConstructor
public class SessionValidator {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final RevokedSessionRepository revokedSessionRepository;

    public boolean isCurrent(String token) {
        UUID userId;
        try {
            userId = UUID.fromString(jwtTokenProvider.getIdFromToken(token));
        } catch (IllegalArgumentException e) {
            return false;
        }

        Integer tokenVersion = jwtTokenProvider.getTokenVersion(token);
        UUID sessionId = jwtTokenProvider.getSessionId(token);
        if (tokenVersion == null || sessionId == null) {
            return false;
        }

        boolean versionMatches = userRepository.findActiveTokenVersion(userId, MemberStatus.REMOVED)
                .filter(current -> Objects.equals(current, tokenVersion))
                .isPresent();
        return versionMatches && !revokedSessionRepository.existsById(sessionId);
    }
}

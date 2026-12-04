package sogang.cnu.backend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * 로그아웃한 로그인 세션. 같은 세션에서 발급된 access/refresh 토큰은 만료 전이라도 거부한다.
 * 세션 최대 수명이 지나면 토큰 자체가 쓸모없어지므로 그때 지운다.
 */
@Entity
@Table(name = "revoked_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RevokedSession {

    @Id
    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    public RevokedSession(UUID sessionId, Instant expiresAt) {
        this.sessionId = sessionId;
        this.expiresAt = expiresAt;
    }
}

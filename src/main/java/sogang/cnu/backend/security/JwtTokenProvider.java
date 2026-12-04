package sogang.cnu.backend.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

@Slf4j
@Component
public class JwtTokenProvider {

    private static final String ROLES_CLAIM = "roles";
    private static final String TOKEN_TYPE_CLAIM = "tokenType";
    private static final String ACCESS_TOKEN_TYPE = "access";
    private static final String REFRESH_TOKEN_TYPE = "refresh";
    private static final String SIGNUP_TOKEN_TYPE = "signup";
    private static final String APPLICATION_TOKEN_TYPE = "application";
    // 세션 무효화용 클레임: 회원의 토큰 버전, 로그인 세션 id, 최초 로그인 시각(epoch 초)
    private static final String VERSION_CLAIM = "ver";
    private static final String SESSION_CLAIM = "sid";
    private static final String AUTH_TIME_CLAIM = "authTime";
    private static final long APPLICATION_TOKEN_EXPIRE_TIME = 1800000L; // 30 minutes

    @Value("${jwt.secret}")
    private String secretKey;

    @Value("${jwt.access-token-expire-time:3600000}")
    private long accessTokenExpireTime;

    @Value("${jwt.refresh-token-expire-time:14400000}")
    private long refreshTokenExpireTime;

    private SecretKey key;

    @PostConstruct
    public void init() {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secretKey));
        log.info("JWT TokenProvider initialized");
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid JWT token: {}", e.getMessage());
            return false;
        }
    }

    public Authentication getAuthentication(String token) {
        Claims claims = getClaims(token);
        UUID userId = UUID.fromString(claims.getSubject());
        String email = claims.getSubject();

        List<String> roles = getStringListClaim(claims, ROLES_CLAIM);

        List<SimpleGrantedAuthority> authorities =
                roles.stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();

        CustomUserDetails principal =
                new CustomUserDetails(userId, email, authorities);

        return new UsernamePasswordAuthenticationToken(principal, token, authorities);
    }

    public String generateAccessToken(UUID id, List<String> roles, int tokenVersion, UUID sessionId) {
        return generateToken(id, roles, accessTokenExpireTime, ACCESS_TOKEN_TYPE, Map.of(
                VERSION_CLAIM, tokenVersion,
                SESSION_CLAIM, sessionId.toString()
        ));
    }

    public String generateRefreshToken(UUID id, int tokenVersion, UUID sessionId, Instant authTime) {
        return generateToken(id, List.of(), refreshTokenExpireTime, REFRESH_TOKEN_TYPE, Map.of(
                VERSION_CLAIM, tokenVersion,
                SESSION_CLAIM, sessionId.toString(),
                AUTH_TIME_CLAIM, authTime.getEpochSecond()
        ));
    }

    public String generateSignupToken(UUID invitationId) {
        Claims claims = Jwts.claims().setSubject(invitationId.toString());
        claims.put(TOKEN_TYPE_CLAIM, SIGNUP_TOKEN_TYPE);

        return Jwts.builder()
                .setClaims(claims)
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    public String generateApplicationToken(UUID applicationId) {
        return generateToken(applicationId, List.of(), APPLICATION_TOKEN_EXPIRE_TIME, APPLICATION_TOKEN_TYPE, Map.of());
    }

    public boolean isApplicationTokenFor(String token, UUID applicationId) {
        try {
            Claims claims = getClaims(token);
            return APPLICATION_TOKEN_TYPE.equals(claims.get(TOKEN_TYPE_CLAIM, String.class))
                    && applicationId.toString().equals(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public boolean isSignupToken(String token) {
        Claims claims = getClaims(token);
        return SIGNUP_TOKEN_TYPE.equals(claims.get(TOKEN_TYPE_CLAIM, String.class));
    }

    private String generateToken(UUID id, List<String> roles, long expireTime, String tokenType,
                                 Map<String, Object> extraClaims) {
        long now = System.currentTimeMillis();
        Date expiration = new Date(now + expireTime);

        Claims claims = Jwts.claims().setSubject(String.valueOf(id));
        claims.put(ROLES_CLAIM, roles);
        claims.put(TOKEN_TYPE_CLAIM, tokenType);
        claims.putAll(extraClaims);

        return Jwts.builder()
                .setClaims(claims)
                .setIssuedAt(new Date(now))
                .setExpiration(expiration)
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    public String getIdFromToken(String token) {
        return getClaims(token).getSubject();
    }

    /** 토큰에 담긴 회원 토큰 버전. 이 기능 도입 전에 발급된 토큰이면 null. */
    public Integer getTokenVersion(String token) {
        Object value = getClaims(token).get(VERSION_CLAIM);
        return value instanceof Number number ? number.intValue() : null;
    }

    /** 로그인 세션 id. 없거나 형식이 틀리면 null. */
    public UUID getSessionId(String token) {
        Object value = getClaims(token).get(SESSION_CLAIM);
        if (!(value instanceof String text)) return null;
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 최초 로그인 시각. refresh 토큰에만 있다. */
    public Instant getAuthTime(String token) {
        Object value = getClaims(token).get(AUTH_TIME_CLAIM);
        return value instanceof Number number ? Instant.ofEpochSecond(number.longValue()) : null;
    }

    public boolean isRefreshToken(String token) {
        Claims claims = getClaims(token);
        return REFRESH_TOKEN_TYPE.equals(claims.get(TOKEN_TYPE_CLAIM, String.class));
    }

    public boolean isAccessToken(String token) {
        Claims claims = getClaims(token);
        return ACCESS_TOKEN_TYPE.equals(claims.get(TOKEN_TYPE_CLAIM, String.class));
    }

    public boolean isTokenExpired(String token) {
        try {
            return getClaims(token).getExpiration().before(new Date());
        } catch (ExpiredJwtException e) {
            return true;
        }
    }

    private Claims getClaims(String token) {
        return Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token).getBody();
    }

    private static List<String> getStringListClaim(Claims claims, String key) {
        Object value = claims.get(key);
        if (value instanceof List<?>) {
            return ((List<?>) value).stream()
                    .filter(item -> item instanceof String)
                    .map(item -> (String) item)
                    .toList();
        }
        return List.of();
    }
}

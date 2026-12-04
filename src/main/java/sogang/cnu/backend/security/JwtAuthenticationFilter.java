package sogang.cnu.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenProvider jwtTokenProvider;
    private final SessionValidator sessionValidator;

    private final List<String> whiteList = List.of(
            "/public/", "/api/auth/signup", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout"
    );

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, SessionValidator sessionValidator) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.sessionValidator = sessionValidator;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String requestURI = request.getRequestURI();
        if(isWhiteListed(requestURI)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = resolveToken(request);
        if (token != null && jwtTokenProvider.validateToken(token) && jwtTokenProvider.isAccessToken(token)) {
            // 탈퇴·비밀번호/권한 변경·로그아웃으로 무효가 된 토큰이면 401을 돌려 클라이언트가 재발급을 시도하게 한다.
            if (!sessionValidator.isCurrent(token)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("text/plain;charset=UTF-8");
                response.getWriter().write("로그인이 필요한 요청입니다.");
                return;
            }

            Authentication auth = jwtTokenProvider.getAuthentication(token);
            SecurityContextHolder.getContext().setAuthentication(auth);

        }
        filterChain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }

    private boolean isWhiteListed(String uri) {
        return whiteList.stream().anyMatch(uri::startsWith);
    }
}

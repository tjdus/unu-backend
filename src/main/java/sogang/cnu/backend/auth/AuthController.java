package sogang.cnu.backend.auth;

import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sogang.cnu.backend.auth.dto.*;
import sogang.cnu.backend.security.CurrentUser;
import sogang.cnu.backend.security.CustomUserDetails;
import sogang.cnu.backend.user.dto.UserResponseDto;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private static final String REFRESH_COOKIE = "refreshToken";

    private final AuthService authService;

    // 로컬 http 개발환경에서는 Secure 쿠키가 저장되지 않으므로 환경에 따라 분기한다.
    // production 컨테이너에서는 REFRESH_COOKIE_SECURE=true 로 주입한다.
    @Value("${auth.cookie.secure:false}")
    private boolean cookieSecure;

    // 리프레시 쿠키 만료를 토큰 만료와 동일하게 맞춰 슬라이딩 4시간을 유지한다.
    @Value("${jwt.refresh-token-expire-time:14400000}")
    private long refreshTokenExpireMs;

    @PostMapping("/signup")
    public ResponseEntity<SignUpResponseDto> signup(@Valid @RequestBody SignUpRequestDto request,
                                                   @RequestParam String token) {
        SignUpResponseDto signUpResponseDto = authService.signUp(request, token);
        return ResponseEntity.ok(signUpResponseDto);
    }

    @PostMapping("/signup/verify")
    public ResponseEntity<SignupEligibilityResponseDto> verifySignupEligibility(
            @RequestParam String token,
            @Valid @RequestBody SignupEligibilityRequestDto request
    ) {
        return ResponseEntity.ok(
                authService.verifySignupEligibility(token, request.getStudentId())
        );
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDto> login(@RequestBody LoginRequestDto loginRequestDto) {
        AuthResult result = authService.login(loginRequestDto);
        return authResponse(result);
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponseDto> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        AuthResult result = authService.refreshToken(refreshToken);
        return authResponse(result);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        // 세션을 서버에서 폐기한 뒤 HttpOnly 쿠키도 만료시켜 제거한다.
        authService.logout(refreshToken);
        ResponseCookie expired = buildRefreshCookie("", 0);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, expired.toString())
                .build();
    }

    // access 토큰과 사용자 정보는 JSON으로, refresh 토큰은 HttpOnly 쿠키로만 내려준다.
    private ResponseEntity<LoginResponseDto> authResponse(AuthResult result) {
        ResponseCookie cookie = buildRefreshCookie(result.refreshToken(), refreshTokenExpireMs / 1000);
        LoginResponseDto body = LoginResponseDto.builder()
                .token(result.accessToken())
                .email(result.email())
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(body);
    }

    private ResponseCookie buildRefreshCookie(String value, long maxAgeSeconds) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAgeSeconds)
                .build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserInfoResponseDto> getCurrentUserInfo(@CurrentUser CustomUserDetails user) {
        UserInfoResponseDto response = authService.getUserInfo(user.getId());
        return ResponseEntity.ok(response);
    }

    @PutMapping("/me")
    public ResponseEntity<UserResponseDto> updateUserInfo(@CurrentUser CustomUserDetails user, @RequestBody UserInfoRequestDto request) {
        UserResponseDto response = authService.update(user.getId(), request);
        return ResponseEntity.ok(response);
    }

    // 다른 기기의 로그인은 끊기고, 이 기기는 응답의 새 토큰·쿠키로 계속 로그인 상태를 유지한다.
    @PatchMapping("/me/password")
    public ResponseEntity<LoginResponseDto> changePassword(@CurrentUser CustomUserDetails user, @RequestBody PasswordUpdateRequestDto request) {
        AuthResult result = authService.updatePassword(user.getId(), request);
        return authResponse(result);
    }
}

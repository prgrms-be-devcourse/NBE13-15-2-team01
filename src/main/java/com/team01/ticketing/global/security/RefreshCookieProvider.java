package com.team01.ticketing.global.security;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class RefreshCookieProvider {

    // 쿠키 이름 (컨트롤러의 @CookieValue에서도 사용)
    public static final String NAME = "refreshToken";
    // refresh 쿠키를 /api/v1/auth 아래 요청(재발급, 로그아웃)에만 보내도록 경로 제한
    public static final String PATH = "/api/v1/auth";

    // 쿠키 수명을 refresh 토큰 수명과 맞추려고 사용
    private final JwtService jwtService;

    public RefreshCookieProvider(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    // 발급 : 새 refresh 토큰을 담은 쿠키 (로그인, 재발급)
    public ResponseCookie create(String refreshToken) {
        return build(refreshToken, jwtService.getRefreshSeconds());
    }

    // 삭제 : 같은 이름·경로에 빈 값과 maxAge 0을 보내면 브라우저가 기존 쿠키를 지움 (로그아웃)
    public ResponseCookie expire() {
        return build("", 0);
    }

    // 공통 속성은 여기에서만 정의해서, 발급 쿠키와 삭제 쿠키의 이름·경로가 항상 같게 유지
    private ResponseCookie build(String value, long maxAgeSeconds) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)         // JS에서 읽을 수 없게 하여 XSS로 탈취되는 것을 막음.
                .secure(false)          // 로컬은 http라서 false (배포 시 https면 true)
                .sameSite("Strict")     // 다른 사이트에서 보낸 요청에는 쿠키를 안 붙임.
                .path(PATH)
                .maxAge(maxAgeSeconds)
                .build();
    }
}

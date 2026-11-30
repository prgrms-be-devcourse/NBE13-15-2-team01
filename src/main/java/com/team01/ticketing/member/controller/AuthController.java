package com.team01.ticketing.member.controller;

import com.team01.ticketing.global.security.JwtService;
import com.team01.ticketing.member.dto.*;
import com.team01.ticketing.member.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "인증")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    // refresh 토큰 쿠키 이름
    private static final String REFRESH_COOKIE_NAME = "refreshToken";
    // refresh 쿠키를 /api/v1/auth 아래 요청(재발급, 로그아웃)에만 보내도록 경로 제한
    private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    private final AuthService authService;
    // 쿠키 유효기간(refresh 만료 시간)을 가져오려고 사용
    private final JwtService jwtService;

    @PostMapping("/login")
    @Operation(summary = "로그인")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {
        LoginResult result = authService.login(request);
        // 쿠키를 응답 헤더에 넣어야 해서 ResponseEntity를 사용
        // body(accessToken과 회원 정보), Set-Cookie 헤더(refreshToken)
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        refreshCookie(result.refreshToken(), jwtService.getRefreshSeconds()).toString())
                .body(result.toResponse());
    }

    @PostMapping("/token/refresh")
    @Operation(summary = "토큰 재발급")
    public ResponseEntity<AccessTokenResponse> reissue(
            // 브라우저가 자동으로 보내는 refresh 쿠키를 꺼냄.
            // required = false : 쿠키가 없을 때 스프링 기본 400이 아니라, 서비스에서 우리 형식의 UNAUTHORIZED(401)로 응답하게 하려고.
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String refreshToken) {
        IssuedTokens tokens = authService.reissue(refreshToken);
        // 로그인과 같은 refreshCookie()로 쿠키를 새 refresh 토큰으로 덮어씀.
        // body에는 새 access 토큰만 보냄.
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        refreshCookie(tokens.refreshToken(), jwtService.getRefreshSeconds()).toString())
                .body(tokens.toResponse());
    }

    // 서버는 토큰을 저장하지 않으므로, 브라우저의 refresh 쿠키를 지우는 것으로 로그아웃 처리
    @PostMapping("/logout")
    @Operation(summary = "로그아웃")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", 0).toString())
                .build();
    }

    // refresh 토큰을 담는 쿠키 생성 (로그인, 재발급, 로그아웃에서 사용)
    // 속성을 한 곳에서만 정의해서 발급 쿠키와 삭제 쿠키의 이름·경로가 항상 같게 유지
    // value : 쿠키에 담을 값 (로그아웃은 빈 값)
    // maxAgeSeconds : 쿠키 수명 (발급은 refresh 토큰 수명, 로그아웃은 0)
    private ResponseCookie refreshCookie(String value, long maxAgeSeconds) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, value)
                .httpOnly(true)     // JS에서 읽을 수 없게 하여 XSS로 탈취되는 것을 막음.
                .secure(false)      // 로컬은 http라서 false
                .sameSite("Strict") // 다른 사이트에서 보낸 요청에는 쿠키를 안 붙임(CSRF 방지)
                .path(REFRESH_COOKIE_PATH)
                .maxAge(maxAgeSeconds)
                .build();
    }
}

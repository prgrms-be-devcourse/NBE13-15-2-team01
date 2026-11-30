package com.team01.ticketing.member.controller;

import com.team01.ticketing.global.security.RefreshCookieProvider;
import com.team01.ticketing.member.dto.*;
import com.team01.ticketing.member.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "인증")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    // refresh 쿠키 발급, 삭제를 담당
    private final RefreshCookieProvider refreshCookieProvider;

    @PostMapping("/login")
    @Operation(summary = "로그인")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {
        LoginResult result = authService.login(request);
        // 쿠키를 응답 헤더에 넣어야 해서 ResponseEntity를 사용
        // body(accessToken과 회원 정보), Set-Cookie 헤더(refreshToken)
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        refreshCookieProvider.create(result.refreshToken()).toString())
                .body(result.toResponse());
    }

    @PostMapping("/token/refresh")
    @Operation(summary = "토큰 재발급")
    public ResponseEntity<AccessTokenResponse> reissue(
            // 브라우저가 자동으로 보내는 refresh 쿠키를 꺼냄.
            // required = false : 쿠키가 없을 때 스프링 기본 400이 아니라, 서비스에서 우리 형식의 UNAUTHORIZED(401)로 응답하게 하려고.
            @CookieValue(name = RefreshCookieProvider.NAME, required = false) String refreshToken) {
        IssuedTokens tokens = authService.reissue(refreshToken);
        // 로그인과 같은 방식으로 쿠키를 새 refresh 토큰으로 덮어씀.
        // body에는 새 access 토큰만 보냄.
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        refreshCookieProvider.create(tokens.refreshToken()).toString())
                .body(tokens.toResponse());
    }

    // 서버는 토큰을 저장하지 않으므로, 브라우저의 refresh 쿠키를 지우는 것으로 로그아웃 처리
    @PostMapping("/logout")
    @Operation(summary = "로그아웃")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookieProvider.expire().toString())
                .build();
    }

}

package com.team01.ticketing.member.controller;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.global.security.RefreshCookieProvider;
import com.team01.ticketing.member.dto.*;
import com.team01.ticketing.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "회원")
@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;
    private final RefreshCookieProvider refreshCookieProvider;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "회원가입")
    public MemberResponse signup(@Valid @RequestBody SignupRequest request) {

        return memberService.signup(request);
    }

    @GetMapping("/me")
    @Operation(summary = "내 정보 조회")
    // 요청 JSON이나 경로의 id를 믿지 않고, 토큰으로 확인된 회원만 조회
    public MemberResponse me(@AuthenticationPrincipal Long memberId) {
        if (memberId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return memberService.getMe(memberId);
    }

    @PutMapping("/me")
    @Operation(summary = "내 정보 수정")
    public MemberResponse updateMe(@AuthenticationPrincipal Long memberId,
                                   @Valid @RequestBody MemberUpdateRequest request) {
        if (memberId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return memberService.updateMe(memberId, request);
    }

    // SecurityConfig의 "/api/v1/members/me" 규칙은 이 경로를 포함하지 않으므로, 여기서 토큰 확인 필수.
    @PutMapping("/me/password")
    @Operation(summary = "비밀번호 변경")
    public ResponseEntity<AccessTokenResponse> changePassword(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody PasswordChangeRequest request) {

        if (memberId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        IssuedTokens tokens = memberService.changePassword(memberId, request);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        refreshCookieProvider.create(tokens.refreshToken()).toString())
                .body(tokens.toResponse());
    }
}

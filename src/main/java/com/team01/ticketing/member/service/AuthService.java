package com.team01.ticketing.member.service;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.global.security.JwtService;
import com.team01.ticketing.global.security.RefreshTokenStore;
import com.team01.ticketing.member.dto.IssuedTokens;
import com.team01.ticketing.member.dto.LoginRequest;
import com.team01.ticketing.member.dto.LoginResult;
import com.team01.ticketing.member.dto.MemberResponse;
import com.team01.ticketing.member.entity.Member;
import com.team01.ticketing.member.repository.MemberRepository;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;


// 로그인, 토큰 재발급, 로그아웃의 처리 순서를 담당. (토큰 발급 및 검증과 같은 인증 흐름)
@Service
@RequiredArgsConstructor
public class AuthService {

    // 이메일, 비밀번호 확인
    private final PasswordAuthenticationService passwordAuthenticationService;
    // 회원 id, role 조회
    private final MemberRepository memberRepository;
    // 토큰 발급
    private final JwtService jwtService;
    // refresh 토큰 저장, 교체, 삭제 (구현체가 메모리인지 Redis인지 모름)
    private final RefreshTokenStore refreshTokenStore;

    // 로그인 : 비밀번호 확인 -> 회원 조회 -> access, refresh 토큰 발급
    // 1. 이메일, 비밀번호 확인 (실패하면 여기서 LOGIN_FAILED(401)이 던져짐)
    // 2. 토큰에 넣을 id와 role 확인을 위해 회원 조회
    // 인증 성공 후 회원이 삭제된 경우를 대비하여 같은 LOGIN_FAILED(401)로 처리
    // 3. access(API 호출용), refresh(재발급용)
    // 4. 새 familyId로 refresh 토큰을 서버에 저장 (이미 있으면 덮어씀 -> 이전 기기의 토큰은 재발급 불가)
    // 5. 컨트롤러가 access와 회원 정보는 body로, refresh는 쿠키로 나눠서 보냄.
    @Transactional(readOnly = true)
    public LoginResult login(LoginRequest request) {
        String email = passwordAuthenticationService.authenticateEmail(request);

        Member member = memberRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));

        IssuedTokens tokens = issueNewFamily(member);

        return new LoginResult(tokens.accessToken(), tokens.refreshToken(), MemberResponse.from(member));
    }

    // 토큰 재발급 : refresh 토큰 검증 -> 회원 조회 -> access, refresh 토큰 재발급
    // 1. refresh 토큰 검증 (서명, 만료, 종류 확인)
    // 쿠키가 없어서 null이 들어와도 parseRefresh가 UNAUTHORIZED(401)로 처리.
    // access 토큰을 넣으면 tokenType이 달라서 401
    // 2. 토큰은 유효해도 그 사이 회원이 삭제되었을 수 있으므로 DB에서 확인.
    // role도 토큰이 아니라 DB의 최신 값을 사용.
    // 3. access, refresh 토큰 모두 재발급 (familyId는 이어받음)
    // 4. 저장된 토큰과 같을 때만 새 토큰으로 교체.
    // 다르면 401. 같은 familyId면 이미 재발급에 쓴 토큰이 다시 온 것(재사용) -> 탈취로 보고 해당 로그인의 토큰 삭제
    // 누가 먼저 썼는지(사용자, 공격자) 구분할 수 없으므로 둘 다 다시 로그인하게 함.
    // familyId가 다르면(로그아웃, 다른 기기 로그인, 비밀번호 변경으로 덮어써짐) 이 요청만 거절. 저장된 토큰은 그대로 둠.
    // 5. 컨트롤러가 access는 body로, refresh는 쿠키로 나눠서 보냄.
    @Transactional(readOnly = true)
    public IssuedTokens reissue(String refreshToken) {
        Claims claims = jwtService.parseRefresh(refreshToken);
        Long memberId = jwtService.getMemberId(claims);
        String familyId = jwtService.getFamilyId(claims);

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));

        IssuedTokens tokens = issueTokens(member, familyId);

        if (!refreshTokenStore.rotate(memberId, refreshToken, tokens.refreshToken(), refreshTtl())) {
            refreshTokenStore.revokeFamily(memberId, familyId);
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        return tokens;
    }

    // 로그아웃 : refresh 토큰 검증 -> 저장된 토큰 삭제
    // 쿠키 삭제는 컨트롤러가 항상 하므로, 여기서는 실패해도 예외를 던지지 않음.
    public void logout(String refreshToken) {
        try {
            Claims claims = jwtService.parseRefresh(refreshToken);

            refreshTokenStore.delete(jwtService.getMemberId(claims), refreshToken);
        } catch (BusinessException ex) {
            // 만료·위조된 토큰은 서버에 지울 것이 없음. 쿠키 삭제는 컨트롤러가 하므로 로그아웃은 성공(204)으로 처리.
        }
    }

    // 비밀번호 변경 후 현재 기기에 새 토큰 발급 (비밀번호 확인은 MemberService에서 끝난 상태)
    // 회원당 refresh 토큰을 하나만 저장하므로, 새 토큰으로 덮어쓰면 다른 기기의 토큰은 재발급 불가
    public IssuedTokens issueAfterPasswordChange(Member member) {
        return issueNewFamily(member);
    }

    // 새 로그인 시작 : 새 familyId로 토큰을 발급하고 저장 (로그인, 비밀번호 변경에서 사용)
    private IssuedTokens issueNewFamily(Member member) {
        String familyId = UUID.randomUUID().toString();
        IssuedTokens tokens = issueTokens(member, familyId);
        refreshTokenStore.save(member.getId(), tokens.refreshToken(), familyId, refreshTtl());
        return tokens;
    }

    // 회원의 access, refresh 토큰을 함께 발급 (로그인, 재발급, 비밀번호 변경에서 사용)
    private IssuedTokens issueTokens(Member member, String familyId) {
        return new IssuedTokens(
                jwtService.createAccess(member.getId(), member.getRole()),
                jwtService.createRefresh(member.getId(), familyId));
    }

    // refresh 토큰을 저장해 둘 시간 (JWT 만료 시간과 같게)
    private Duration refreshTtl() {
        return Duration.ofSeconds(jwtService.getRefreshSeconds());
    }
}

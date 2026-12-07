package com.team01.ticketing.global.security;

import java.time.Duration;

// AuthService는 이 인터페이스에만 의존 -> Redis로 바꿔도 AuthService 수정 없음
public interface RefreshTokenStore {

    void save(Long memberId, String refreshToken, String familyId, Duration ttl);

    boolean rotate(Long memberId, String oldToken, String newToken, Duration ttl);

    void delete(Long memberId, String refreshToken);

    // 저장된 토큰이 같은 familyId일 때만 삭제 (재사용 감지 시 해당 로그인 전체 무효화)
    void revokeFamily(Long memberId, String familyId);
}

package com.team01.ticketing.global.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

// RefreshTokenStore의 메모리 구현체. 서버를 재시작하면 저장된 토큰이 사라짐 (다시 로그인).
// 교체·삭제는 저장된 토큰과 값이 같을 때만 실행 (예전 토큰으로 현재 로그인을 끊지 못하게)
@Component
public class InMemoryRefreshTokenStore implements RefreshTokenStore {

    private final Map<Long, StoredToken> tokens = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryRefreshTokenStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void save(Long memberId, String refreshToken, String familyId, Duration ttl) {
        tokens.put(memberId, newStoredToken(refreshToken, familyId, ttl));
    }

    @Override
    public boolean rotate(Long memberId, String oldToken, String newToken, Duration ttl) {
        StoredToken current = tokens.get(memberId);

        if (current == null
                || !current.matches(oldToken)
                || current.isExpiredAt(clock.instant())) {
            return false;
        }

        // 교체해도 같은 로그인이므로 familyId는 그대로 유지
        return tokens.replace(memberId, current, newStoredToken(newToken, current.familyId(), ttl));
    }

    @Override
    public void delete(Long memberId, String refreshToken) {
        StoredToken current = tokens.get(memberId);

        if (current != null && current.matches(refreshToken)) {
            tokens.remove(memberId, current);
        }
    }

    @Override
    public void revokeFamily(Long memberId, String familyId) {
        StoredToken current = tokens.get(memberId);

        if (current != null && current.familyId().equals(familyId)) {
            tokens.remove(memberId, current);
        }
    }

    // 1시간마다 만료된 토큰을 메모리에서 정리 (로그아웃하지 않고 떠난 회원의 토큰이 쌓이는 것을 막음)
    // 스프링이 호출 : 기준 시각을 Clock에서 얻어 넘김
    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void removeExpiredTokens() {
        removeExpiredAt(clock.instant());
    }

    // 기준 시각을 받아 정리하는 부분을 분리해서, 테스트에서 시간을 기다리지 않고 확인할 수 있게 함.
    // 실제 정리 : 기준 시각을 매개변수로 받음
    void removeExpiredAt(Instant now) {
        tokens.values().removeIf(stored -> stored.isExpiredAt(now));
    }

    // 현재 시각 + ttl을 만료 시각으로 하는 저장 값 생성 (save, rotate에서 사용)
    private StoredToken newStoredToken(String token, String familyId, Duration ttl) {
        return new StoredToken(token, familyId, clock.instant().plus(ttl));
    }

    private record StoredToken(String token, String familyId, Instant expiresAt) {

        boolean matches(String other) {
            return token.equals(other);
        }

        boolean isExpiredAt(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}

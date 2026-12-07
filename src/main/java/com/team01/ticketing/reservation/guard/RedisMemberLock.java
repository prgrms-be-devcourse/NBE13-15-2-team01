package com.team01.ticketing.reservation.guard;

import com.team01.ticketing.global.redis.RedisLockClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import java.time.Duration;

// 스위치가 켜져 있을 때 쓰는 구현체: 회원마다 레디스 키를 잡고, 앞 요청이 쥐고 있으면 잠깐씩 쉬며 다시 시도
@Slf4j
@Component
@ConditionalOnProperty(name = "ticketing.redis.enabled", havingValue = "true")
@RequiredArgsConstructor
class RedisMemberLock implements MemberLock {

    private static final String KEY_PREFIX = "ticketing:member-lock:";
    // 해제 전에 서버가 죽었을 때만 이 시간이 지나서 풀림
    private static final Duration TTL = Duration.ofSeconds(5);
    private static final Duration WAIT = Duration.ofSeconds(3);
    private static final long RETRY_INTERVAL_MILLIS = 50;

    private final RedisLockClient lockClient;

    @Override
    public boolean lock(Long memberId, String token) {
        // 대기 시간은 실제 경과 시간으로 잼 (주입 Clock은 테스트에서 고정됨)
        long deadline = System.nanoTime() + WAIT.toNanos();
        try {
            while (System.nanoTime() < deadline) {
                if (lockClient.tryLock(key(memberId), token, TTL)) {
                    return true;
                }
                Thread.sleep(RETRY_INTERVAL_MILLIS);
            }
            log.warn("회원 락 대기 시간 초과, DB 회원 잠금에 맡김: memberId={}", memberId);
            return false;
        } catch (DataAccessException e) {
            log.warn("회원 락 확인 실패, DB 회원 잠금에 맡김: {}", e.getMessage());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public void unlock(Long memberId, String token) {
        try {
            lockClient.unlock(key(memberId), token);
        } catch (DataAccessException e) {
            log.warn("회원 락 해제 실패, 만료 시간에 맡김: {}", e.getMessage());
        }
    }

    private String key(Long memberId) {
        return KEY_PREFIX + memberId;
    }
}

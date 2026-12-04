package com.team01.ticketing.reservation.guard;

import com.team01.ticketing.global.redis.RedisLockClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

// 스위치가 켜져 있을 때 쓰는 구현체: 좌석마다 레디스 키를 잡아서, 먼저 잡은 요청만 DB로 보냄
@Slf4j
@Component
@ConditionalOnProperty(name = "ticketing.redis.enabled", havingValue = "true")
@RequiredArgsConstructor
class RedisSeatGate implements SeatGate {

    private static final String KEY_PREFIX = "ticketing:seat-gate:";
    // 해제 전에 서버가 죽었을 때만 이 시간이 지나서 풀림
    private static final Duration TTL = Duration.ofSeconds(5);

    private final RedisLockClient lockClient;

    @Override
    public boolean tryAcquire(List<Long> seatIds, String token) {
        try {
            return lockClient.tryLockAll(keys(seatIds), token, TTL);
        } catch (DataAccessException e) {
            log.warn("좌석 문지기 확인 실패, DB 확인에 맡김: {}", e.getMessage());
            return true;
        }
    }

    @Override
    public void release(List<Long> seatIds, String token) {
        try {
            lockClient.unlockAll(keys(seatIds), token);
        } catch (DataAccessException e) {
            log.warn("좌석 문지기 해제 실패, 만료 시간에 맡김: {}", e.getMessage());
        }
    }

    private List<String> keys(List<Long> seatIds) {
        return seatIds.stream()
                .map(seatId -> KEY_PREFIX + seatId)
                .toList();
    }
}

package com.team01.ticketing.reservation.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// 스위치가 켜져 있을 때 쓰는 구현체: 잡힌 좌석 ID를 쉼표로 이은 문자열로 레디스에 저장 (예: 좌석 2, 5번이면 "2,5")
// 레디스가 응답하지 않으면 캐시 없는 것처럼 동작함
@Slf4j
@Component
@ConditionalOnProperty(name = "ticketing.redis.enabled", havingValue = "true")
@RequiredArgsConstructor
class RedisReservedSeatCache implements ReservedSeatCache {

    private static final String KEY_PREFIX = "ticketing:reserved-seats:";
    // 결제 만료 취소처럼 캐시를 지우지 못하는 경로가 있어서 짧게 둠
    private static final Duration TTL = Duration.ofSeconds(1);
    private static final String DELIMITER = ",";

    private final StringRedisTemplate redis;

    @Override
    public Optional<Set<Long>> get(Long scheduleId) {
        try {
            String value = redis.opsForValue().get(key(scheduleId));
            return Optional.ofNullable(value).map(this::toSeatIds);
        } catch (DataAccessException e) {
            log.warn("잡힌 좌석 캐시 조회 실패, DB에서 읽음 (scheduleId={}): {}", scheduleId, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void put(Long scheduleId, Set<Long> seatIds) {
        try {
            redis.opsForValue().set(key(scheduleId), toValue(seatIds), TTL);
        } catch (DataAccessException e) {
            log.warn("잡힌 좌석 캐시 저장 실패 (scheduleId={}): {}", scheduleId, e.getMessage());
        }
    }

    @Override
    public void evict(Long scheduleId) {
        try {
            redis.delete(key(scheduleId));
        } catch (DataAccessException e) {
            log.warn("잡힌 좌석 캐시 삭제 실패, 만료 시간 뒤 갱신됨 (scheduleId={}): {}", scheduleId, e.getMessage());
        }
    }

    private String key(Long scheduleId) {
        return KEY_PREFIX + scheduleId;
    }

    private String toValue(Set<Long> seatIds) {
        return seatIds.stream()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(DELIMITER));
    }

    // 빈 문자열은 잡힌 좌석 0개
    private Set<Long> toSeatIds(String value) {
        if (value.isEmpty()) {
            return Set.of();
        }
        return Arrays.stream(value.split(DELIMITER))
                .map(Long::valueOf)
                .collect(Collectors.toSet());
    }
}

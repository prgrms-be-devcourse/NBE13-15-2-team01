package com.team01.ticketing.reservation.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;

// 스위치가 꺼져 있을 때 쓰는 구현체: 캐시 없이 매번 DB에서 읽게 함
@Component
@ConditionalOnProperty(name = "ticketing.redis.enabled", havingValue = "false", matchIfMissing = true)
class NoOpReservedSeatCache implements ReservedSeatCache {

    @Override
    public Optional<Set<Long>> get(Long scheduleId) {
        return Optional.empty();
    }

    @Override
    public void put(Long scheduleId, Set<Long> seatIds) {
    }

    @Override
    public void evict(Long scheduleId) {
    }
}

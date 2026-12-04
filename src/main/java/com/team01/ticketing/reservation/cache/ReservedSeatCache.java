package com.team01.ticketing.reservation.cache;

import java.util.Optional;
import java.util.Set;

// 회차별 잡힌 좌석 ID 캐시 (스위치에 따라 레디스 구현체 또는 아무것도 안하는 구현체가 등록됨)
public interface ReservedSeatCache {

    // 캐시에 없으면 빈 Optional, 잡힌 좌석이 0개면 빈 Set
    Optional<Set<Long>> get(Long scheduleId);

    void put(Long scheduleId, Set<Long> seatIds);

    void evict(Long scheduleId);
}

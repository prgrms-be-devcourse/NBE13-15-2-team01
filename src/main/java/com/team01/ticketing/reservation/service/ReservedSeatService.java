package com.team01.ticketing.reservation.service;

import com.team01.ticketing.reservation.cache.ReservedSeatCache;
import com.team01.ticketing.reservation.entity.ReservationSeat;
import com.team01.ticketing.reservation.repository.ReservationSeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.stream.Collectors;

// 회차별 잡힌 좌석 ID 조회. 캐시에 있으면 캐시에서, 없으면 DB에서 읽고 캐시에 넣음
@Service
@RequiredArgsConstructor
public class ReservedSeatService {

    private final ReservationSeatRepository reservationSeatRepository;
    private final ReservedSeatCache reservedSeatCache;

    public Set<Long> getReservedSeatIds(Long scheduleId) {
        return reservedSeatCache.get(scheduleId)
                .orElseGet(() -> loadAndCache(scheduleId));
    }

    // 좌석이 바뀐 회차의 캐시를 지움
    public void evict(Long scheduleId) {
        reservedSeatCache.evict(scheduleId);
    }

    private Set<Long> loadAndCache(Long scheduleId) {
        Set<Long> seatIds = reservationSeatRepository.findByScheduleIdAndActiveSeatIdIsNotNull(scheduleId).stream()
                .map(ReservationSeat::getActiveSeatId)
                .collect(Collectors.toSet());
        reservedSeatCache.put(scheduleId, seatIds);
        return seatIds;
    }
}

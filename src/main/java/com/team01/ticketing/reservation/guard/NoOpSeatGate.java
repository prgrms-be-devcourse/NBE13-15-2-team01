package com.team01.ticketing.reservation.guard;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

// 스위치가 꺼져 있을 때 쓰는 구현체: 항상 통과시켜서 같은 좌석 확인을 DB에 맡김
@Component
@ConditionalOnProperty(name = "ticketing.redis.enabled", havingValue = "false", matchIfMissing = true)
class NoOpSeatGate implements SeatGate {

    @Override
    public boolean tryAcquire(List<Long> seatIds, String token) {
        return true;
    }

    @Override
    public void release(List<Long> seatIds, String token) {
    }
}

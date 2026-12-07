package com.team01.ticketing.reservation.guard;

import java.util.List;

// 같은 좌석 동시 예매를 DB에 가기 전에 거름
public interface SeatGate {

    // 좌석이 전부 비어 있으면 전부 잡고 true, 하나라도 잡혀 있으면 아무것도 안 잡고 false
    boolean tryAcquire(List<Long> seatIds, String token);

    // 내 토큰으로 잡은 좌석만 풂
    void release(List<Long> seatIds, String token);
}

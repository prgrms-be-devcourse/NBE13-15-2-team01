package com.team01.ticketing.reservation.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationExpirationScheduler {

    private final ReservationExpirationService expirationService;

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    public void releaseExpiredReservations() {
        int released = 0;
        for (Long reservationId : expirationService.findOverdueIds()) {
            try {
                if (expirationService.expire(reservationId)) {
                    released++;
                }
            } catch (RuntimeException e) {
                log.warn("예매 {} 만료 처리에 실패했습니다: {}", reservationId, e.getMessage());
            }
        }
        if (released > 0) {
            log.info("결제 시간이 지난 예매 {}건을 취소하고 좌석을 풀었습니다.", released);
        }
    }
}

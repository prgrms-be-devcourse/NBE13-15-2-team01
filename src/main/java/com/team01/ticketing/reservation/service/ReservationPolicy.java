package com.team01.ticketing.reservation.service;

import com.team01.ticketing.schedule.Schedule;
import com.team01.ticketing.schedule.ScheduleStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

@Component
public class ReservationPolicy {

    // 한 회원이 한 회차에 예매할 수 있는 최대 좌석 수 (ErrorCode.TICKET_LIMIT_EXCEEDED 메시지와 맞춤)
    public static final int MAX_SEATS_PER_SCHEDULE = 3;

    // 회차 시작 몇 개월 전 00:00부터 예매를 여는지
    public static final int BOOKING_OPEN_MONTHS_BEFORE = 1;

    public static final int PAYMENT_TIMEOUT_MINUTES = 15;

    private final Clock clock;

    public ReservationPolicy(Clock clock) {
        this.clock = clock;
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    // 열린 회차 + 예매 오픈 이후 + 시작 전이어야 예매 가능 (오픈 정각부터 가능, 시작 정각부터 불가)
    public boolean isBookable(Schedule schedule, LocalDateTime now) {
        LocalDateTime startAt = schedule.getStartAt();
        return schedule.getStatus() == ScheduleStatus.OPEN
                && !now.isBefore(bookingOpenAt(startAt))
                && now.isBefore(startAt);
    }

    public static LocalDateTime paymentDeadline(LocalDateTime reservedAt) {
        return reservedAt.plusMinutes(PAYMENT_TIMEOUT_MINUTES);
    }

    public boolean isPaymentExpired(LocalDateTime reservedAt, LocalDateTime now) {
        return !now.isBefore(paymentDeadline(reservedAt));
    }

    // 이미 예매 중인 좌석 수 + 이번 요청 좌석 수가 회차당 최대 매수 이하인지 확인
    public boolean isWithinTicketLimit(long reservedCount, int requestCount) {
        return reservedCount + requestCount <= MAX_SEATS_PER_SCHEDULE;
    }

    // 공연 시작 전까지 취소 가능 (시작 정각부터 불가). 회차가 마감돼도 시작 전이면 취소 가능
    public boolean isCancellable(Schedule schedule, LocalDateTime now) {
        return now.isBefore(schedule.getStartAt());
    }

    // 예매 오픈 시각: 회차 시작일 기준 1개월 전 00:00
    private LocalDateTime bookingOpenAt(LocalDateTime startAt) {
        return startAt.toLocalDate().minusMonths(BOOKING_OPEN_MONTHS_BEFORE).atStartOfDay();
    }
}

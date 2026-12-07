package com.team01.ticketing.reservation;

import com.team01.ticketing.reservation.service.ReservationPolicy;
import com.team01.ticketing.schedule.Schedule;
import com.team01.ticketing.schedule.ScheduleStatus;
import com.team01.ticketing.support.TestClocks;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class ReservationPolicyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);

    // 12/8 19:00 회차의 예매 오픈은 12/1 00:00
    private static final LocalDateTime SHOW_START = LocalDateTime.of(2026, 12, 8, 19, 0);
    private final ReservationPolicy policy = new ReservationPolicy(TestClocks.fixedAt(NOW));

    @Test
    @DisplayName("now()는 주입한 Clock 기준 시각을 돌려준다")
    void nowUsesClock() {
        assertThat(policy.now()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("예매 오픈(시작 1개월 전 00:00) 1초 전에는 예매할 수 없다")
    void notBookableOneSecondBeforeOpen() {
        LocalDateTime beforeOpen = LocalDateTime.of(2026, 11, 7, 23, 59, 59);
        assertThat(policy.isBookable(schedule(ScheduleStatus.OPEN, SHOW_START), beforeOpen)).isFalse();
    }

    @Test
    @DisplayName("예매 오픈 정각부터 예매할 수 있다")
    void bookableAtOpen() {
        LocalDateTime openAt = LocalDateTime.of(2026, 11, 8, 0, 0);
        assertThat(policy.isBookable(schedule(ScheduleStatus.OPEN, SHOW_START), openAt)).isTrue();
    }

    @Test
    @DisplayName("열린 회차는 시작 1초 전까지 예매할 수 있다")
    void bookableUntilOneSecondBeforeStart() {
        assertThat(policy.isBookable(schedule(ScheduleStatus.OPEN, SHOW_START), SHOW_START.minusSeconds(1))).isTrue();
    }

    @Test
    @DisplayName("시작 시각 정각부터는 예매할 수 없다")
    void notBookableAtStart() {
        assertThat(policy.isBookable(schedule(ScheduleStatus.OPEN, SHOW_START), SHOW_START)).isFalse();
    }

    @Test
    @DisplayName("마감된 회차는 예매 기간이어도 예매할 수 없다")
    void notBookableWhenClosed() {
        assertThat(policy.isBookable(schedule(ScheduleStatus.CLOSED, SHOW_START), NOW)).isFalse();
    }

    @Test
    @DisplayName("이미 예매 중인 좌석과 합쳐 최대 매수(3석)까지는 예매할 수 있다")
    void withinTicketLimit() {
        assertThat(policy.isWithinTicketLimit(1, 2)).isTrue();
    }

    @Test
    @DisplayName("이미 예매 중인 좌석과 합쳐 최대 매수(3석)를 넘으면 예매할 수 없다")
    void exceedsTicketLimit() {
        assertThat(policy.isWithinTicketLimit(2, 2)).isFalse();
    }

    @Test
    @DisplayName("공연 시작 1초 전까지 취소할 수 있다")
    void cancellableUntilOneSecondBeforeStart() {
        assertThat(policy.isCancellable(schedule(ScheduleStatus.OPEN, SHOW_START), SHOW_START.minusSeconds(1))).isTrue();
    }

    @Test
    @DisplayName("공연 시작 정각부터는 취소할 수 없다")
    void notCancellableAtStart() {
        assertThat(policy.isCancellable(schedule(ScheduleStatus.OPEN, SHOW_START), SHOW_START)).isFalse();
    }

    @Test
    @DisplayName("마감된 회차도 공연 시작 전이면 취소할 수 있다")
    void cancellableWhenClosedBeforeStart() {
        assertThat(policy.isCancellable(schedule(ScheduleStatus.CLOSED, SHOW_START), SHOW_START.minusSeconds(1))).isTrue();
    }

    @Test
    @DisplayName("결제 마감(예매 후 15분) 1초 전까지는 결제 시간이 남아 있다")
    void paymentNotExpiredBeforeDeadline() {
        assertThat(policy.isPaymentExpired(NOW, NOW.plusMinutes(15).minusSeconds(1))).isFalse();
    }

    @Test
    @DisplayName("결제 마감 정각부터 결제 시간이 지난 것으로 본다")
    void paymentExpiredAtDeadline() {
        assertThat(policy.isPaymentExpired(NOW, NOW.plusMinutes(15))).isTrue();
    }

    private Schedule schedule(ScheduleStatus status, LocalDateTime startAt) {
        Schedule schedule = mock(Schedule.class);
        given(schedule.getStatus()).willReturn(status);
        given(schedule.getStartAt()).willReturn(startAt);
        return schedule;
    }
}

package com.team01.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationSeat;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import com.team01.ticketing.reservation.service.ReservationExpirationService;
import com.team01.ticketing.reservation.service.ReservationPolicy;
import com.team01.ticketing.support.TestClocks;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReservationExpirationServiceTest {

    private static final LocalDateTime RESERVED_AT = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final Long RESERVATION = 100L;

    @Mock
    ReservationRepository reservationRepository;

    private ReservationExpirationService serviceAt(LocalDateTime now) {
        return new ReservationExpirationService(reservationRepository,
                new ReservationPolicy(TestClocks.fixedAt(now)));
    }

    private Reservation pending() {
        return Reservation.create(1L, 10L, List.of(1L, 2L), RESERVED_AT);
    }

    @Test
    @DisplayName("현재 시각 15분 전 이전에 생성된 결제 대기 예매 ID만 조회한다")
    void findOverdueIdsUsesPaymentTimeout() {
        LocalDateTime now = RESERVED_AT.plusMinutes(20);
        given(reservationRepository.findOverdueIds(ReservationStatus.PENDING, now.minusMinutes(15)))
                .willReturn(List.of(RESERVATION));

        assertThat(serviceAt(now).findOverdueIds()).containsExactly(RESERVATION);
    }

    @Test
    @DisplayName("결제 시간이 지난 예매는 취소되고 좌석이 풀린다")
    void expireOverdueReservation() {
        Reservation reservation = pending();
        given(reservationRepository.findByIdForUpdate(RESERVATION)).willReturn(Optional.of(reservation));

        boolean expired = serviceAt(RESERVED_AT.plusMinutes(15)).expire(RESERVATION);

        assertThat(expired).isTrue();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELED);
        assertThat(reservation.getCanceledAt()).isEqualTo(RESERVED_AT.plusMinutes(15));
        assertThat(reservation.getSeats()).extracting(ReservationSeat::getActiveSeatId).containsOnlyNulls();
    }

    @Test
    @DisplayName("아직 결제 시간이 남은 예매는 그대로 둔다")
    void keepReservationWithinDeadline() {
        Reservation reservation = pending();
        given(reservationRepository.findByIdForUpdate(RESERVATION)).willReturn(Optional.of(reservation));

        boolean expired = serviceAt(RESERVED_AT.plusMinutes(14)).expire(RESERVATION);

        assertThat(expired).isFalse();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.PENDING);
    }

    @Test
    @DisplayName("조회 후 결제가 먼저 끝난 예매는 취소하지 않는다")
    void keepReservationPaidInTheMeantime() {
        Reservation reservation = pending();
        reservation.confirm();
        given(reservationRepository.findByIdForUpdate(RESERVATION)).willReturn(Optional.of(reservation));

        boolean expired = serviceAt(RESERVED_AT.plusMinutes(30)).expire(RESERVATION);

        assertThat(expired).isFalse();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(reservation.getSeats()).extracting(ReservationSeat::getActiveSeatId)
                .containsExactly(1L, 2L);
    }

    @Test
    @DisplayName("이미 사라진 예매는 무시한다")
    void ignoreMissingReservation() {
        given(reservationRepository.findByIdForUpdate(RESERVATION)).willReturn(Optional.empty());

        assertThat(serviceAt(RESERVED_AT.plusMinutes(30)).expire(RESERVATION)).isFalse();
    }
}

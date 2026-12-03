package com.team01.ticketing.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationSeat;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import com.team01.ticketing.reservation.service.ReservationPolicy;
import com.team01.ticketing.seat.Seat;
import com.team01.ticketing.seat.SeatRepository;
import com.team01.ticketing.support.TestClocks;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PaymentServiceTest {

    private static final LocalDateTime RESERVED_AT = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final Long MEMBER = 1L;
    private static final Long OTHER_MEMBER = 2L;
    private static final Long SCHEDULE = 10L;
    private static final Long RESERVATION = 100L;
    private static final PaymentRequest CARD = new PaymentRequest("1234567812345678", "12/30", "123");

    @Mock
    ReservationRepository reservationRepository;
    @Mock
    PaymentRepository paymentRepository;
    @Mock
    SeatRepository seatRepository;

    private PaymentService serviceAt(LocalDateTime now) {
        return new PaymentService(reservationRepository, paymentRepository, seatRepository,
                new ReservationPolicy(TestClocks.fixedAt(now)));
    }

    private Reservation pendingReservation() {
        Seat firstSeat = seat(1L, 150000);
        Seat secondSeat = seat(2L, 110000);
        Reservation reservation = Reservation.create(MEMBER, SCHEDULE, List.of(1L, 2L), RESERVED_AT);
        given(reservationRepository.findByIdForUpdate(RESERVATION)).willReturn(Optional.of(reservation));
        given(seatRepository.findAllById(any())).willReturn(List.of(firstSeat, secondSeat));
        given(paymentRepository.save(any(Payment.class))).willAnswer(inv -> inv.getArgument(0));
        return reservation;
    }

    private Seat seat(Long id, int price) {
        Seat seat = mock(Seat.class);
        given(seat.getId()).willReturn(id);
        given(seat.getPrice()).willReturn(price);
        return seat;
    }

    @Test
    @DisplayName("결제하면 예매와 좌석이 확정되고 총액이 결제 내역에 기록된다")
    void paySuccess() {
        Reservation reservation = pendingReservation();

        PaymentResponse response = serviceAt(RESERVED_AT.plusMinutes(5)).pay(MEMBER, RESERVATION, CARD);

        assertThat(response.amount()).isEqualTo(260000);
        assertThat(response.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(response.cardNumber()).isEqualTo("**** **** **** 5678");
        assertThat(response.paidAt()).isEqualTo(RESERVED_AT.plusMinutes(5));
        assertThat(response.reservationStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(reservation.getSeats()).extracting(ReservationSeat::getStatus)
                .containsOnly(ReservationStatus.CONFIRMED);
        assertThat(reservation.getSeats()).extracting(ReservationSeat::getActiveSeatId)
                .containsExactly(1L, 2L);
        verify(paymentRepository).save(any(Payment.class));
    }

    @Test
    @DisplayName("결제 마감 1분 전까지는 결제할 수 있다")
    void payJustBeforeDeadline() {
        Reservation reservation = pendingReservation();

        serviceAt(RESERVED_AT.plusMinutes(14).plusSeconds(59)).pay(MEMBER, RESERVATION, CARD);

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    @DisplayName("15분이 지나면 결제가 거절되고 예매가 취소되어 좌석이 풀린다")
    void payAfterDeadline() {
        Reservation reservation = pendingReservation();

        BusinessException e = assertThrows(BusinessException.class,
                () -> serviceAt(RESERVED_AT.plusMinutes(15)).pay(MEMBER, RESERVATION, CARD));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_TIME_EXPIRED);
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELED);
        assertThat(reservation.getSeats()).extracting(ReservationSeat::getActiveSeatId)
                .containsOnlyNulls();
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("다른 사람의 예매는 결제할 수 없다")
    void payOthersReservation() {
        pendingReservation();

        BusinessException e = assertThrows(BusinessException.class,
                () -> serviceAt(RESERVED_AT.plusMinutes(1)).pay(OTHER_MEMBER, RESERVATION, CARD));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_RESERVATION_OWNER);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("이미 결제한 예매를 다시 결제하면 실패한다")
    void payTwice() {
        Reservation reservation = pendingReservation();
        reservation.confirm();

        BusinessException e = assertThrows(BusinessException.class,
                () -> serviceAt(RESERVED_AT.plusMinutes(1)).pay(MEMBER, RESERVATION, CARD));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_ALREADY_COMPLETED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("취소된 예매는 결제할 수 없다")
    void payCanceledReservation() {
        Reservation reservation = pendingReservation();
        reservation.cancel(RESERVED_AT.plusMinutes(1));

        BusinessException e = assertThrows(BusinessException.class,
                () -> serviceAt(RESERVED_AT.plusMinutes(2)).pay(MEMBER, RESERVATION, CARD));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_ALREADY_CANCELED);
    }

    @Test
    @DisplayName("없는 예매면 404")
    void payMissingReservation() {
        given(reservationRepository.findByIdForUpdate(RESERVATION)).willReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class,
                () -> serviceAt(RESERVED_AT).pay(MEMBER, RESERVATION, CARD));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_NOT_FOUND);
    }

    @Test
    @DisplayName("카드번호는 요청 문자열에 노출되지 않는다")
    void requestIsMaskedInToString() {
        assertThat(CARD.toString()).doesNotContain("1234567812345678");
    }
}

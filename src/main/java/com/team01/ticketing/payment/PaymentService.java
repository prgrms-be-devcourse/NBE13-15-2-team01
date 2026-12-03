package com.team01.ticketing.payment;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationSeat;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import com.team01.ticketing.reservation.service.ReservationPolicy;
import com.team01.ticketing.seat.Seat;
import com.team01.ticketing.seat.SeatRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final ReservationRepository reservationRepository;
    private final PaymentRepository paymentRepository;
    private final SeatRepository seatRepository;
    private final ReservationPolicy reservationPolicy;

    @Transactional(noRollbackFor = BusinessException.class)
    public PaymentResponse pay(Long memberId, Long reservationId, PaymentRequest request) {
        LocalDateTime now = reservationPolicy.now();
        Reservation reservation = reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESERVATION_NOT_FOUND));
        if (!reservation.getMemberId().equals(memberId)) {
            throw new BusinessException(ErrorCode.NOT_RESERVATION_OWNER);
        }
        ensurePayable(reservation, now);

        int amount = totalPrice(reservation);
        reservation.confirm();
        Payment payment = paymentRepository.save(
                Payment.paid(reservation.getId(), memberId, amount, request.cardNumber(), now));
        return PaymentResponse.of(payment, reservation);
    }

    private void ensurePayable(Reservation reservation, LocalDateTime now) {
        switch (reservation.getStatus()) {
            case CONFIRMED -> throw new BusinessException(ErrorCode.PAYMENT_ALREADY_COMPLETED);
            case CANCELED -> throw new BusinessException(ErrorCode.RESERVATION_ALREADY_CANCELED);
            case PENDING -> {
                if (reservationPolicy.isPaymentExpired(reservation.getReservedAt(), now)) {
                    reservation.cancel(now);
                    throw new BusinessException(ErrorCode.PAYMENT_TIME_EXPIRED);
                }
            }
        }
    }

    private int totalPrice(Reservation reservation) {
        List<Long> seatIds = reservation.getSeats().stream().map(ReservationSeat::getSeatId).toList();
        List<Seat> seats = seatRepository.findAllById(seatIds);
        if (seats.size() != seatIds.size()) {
            throw new BusinessException(ErrorCode.SEAT_NOT_FOUND);
        }
        return seats.stream().mapToInt(Seat::getPrice).sum();
    }
}

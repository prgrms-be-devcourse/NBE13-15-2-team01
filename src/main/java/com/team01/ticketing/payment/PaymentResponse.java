package com.team01.ticketing.payment;

import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import java.time.LocalDateTime;

public record PaymentResponse(
        Long paymentId,
        Long reservationId,
        int amount,
        PaymentStatus status,
        String cardNumber,
        LocalDateTime paidAt,
        ReservationStatus reservationStatus) {

    public static PaymentResponse of(Payment payment, Reservation reservation) {
        return new PaymentResponse(
                payment.getId(),
                payment.getReservationId(),
                payment.getAmount(),
                payment.getStatus(),
                payment.maskedCardNumber(),
                payment.getPaidAt(),
                reservation.getStatus());
    }
}

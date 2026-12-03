package com.team01.ticketing.reservation.dto;

import com.team01.ticketing.performance.Performance;
import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.schedule.Schedule;
import com.team01.ticketing.seat.Seat;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

public record MyReservationDetailResponse(
        Long reservationId,
        ReservationStatus status,
        LocalDateTime reservedAt,
        LocalDateTime expiresAt,
        LocalDateTime canceledAt,
        Long performanceId,
        String performanceTitle,
        String posterUrl,
        String venueName,
        Long scheduleId,
        LocalDateTime startAt,
        int totalPrice,
        List<ReservationResponse.SeatResponse> seats) {

    public static MyReservationDetailResponse of(Reservation reservation, Schedule schedule,
                                                 Performance performance, List<Seat> seats) {
        List<ReservationResponse.SeatResponse> seatResponses = seats.stream()
                .sorted(Comparator.comparing(Seat::getId))
                .map(ReservationResponse.SeatResponse::from)
                .toList();

        int totalPrice = seatResponses.stream()
                .mapToInt(ReservationResponse.SeatResponse::price)
                .sum();

        return new MyReservationDetailResponse(
                reservation.getId(),
                reservation.getStatus(),
                reservation.getReservedAt(),
                reservation.getExpiresAt(),
                reservation.getCanceledAt(),
                performance.getId(),
                performance.getTitle(),
                performance.getPosterUrl(),
                performance.getVenueName(),
                schedule.getId(),
                schedule.getStartAt(),
                totalPrice,
                seatResponses);
    }
}

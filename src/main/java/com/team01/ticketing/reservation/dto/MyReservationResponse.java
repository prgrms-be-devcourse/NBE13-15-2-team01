package com.team01.ticketing.reservation.dto;

import com.team01.ticketing.performance.Performance;
import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.schedule.Schedule;
import com.team01.ticketing.seat.Seat;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

public record MyReservationResponse(
        Long reservationId,
        ReservationStatus status,
        LocalDateTime reservedAt,
        Long performanceId,
        String performanceTitle,
        Long scheduleId,
        LocalDateTime startAt,
        int totalPrice,
        List<ReservationResponse.SeatResponse> seats) {

    public static MyReservationResponse of(Reservation reservation, Schedule schedule,
                                           Performance performance, List<Seat> seats) {
        List<ReservationResponse.SeatResponse> seatResponses = seats.stream()
                .sorted(Comparator.comparing(Seat::getId))
                .map(ReservationResponse.SeatResponse::from)
                .toList();

        int totalPrice = seatResponses.stream()
                .mapToInt(ReservationResponse.SeatResponse::price)
                .sum();

        return new MyReservationResponse(
                reservation.getId(),
                reservation.getStatus(),
                reservation.getReservedAt(),
                performance.getId(),
                performance.getTitle(),
                schedule.getId(),
                schedule.getStartAt(),
                totalPrice,
                seatResponses);
    }
}

package com.team01.ticketing.reservation.service;

import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReservationExpirationService {

    private final ReservationRepository reservationRepository;
    private final ReservationPolicy reservationPolicy;

    @Transactional(readOnly = true)
    public List<Long> findOverdueIds() {
        LocalDateTime limit = reservationPolicy.now().minusMinutes(ReservationPolicy.PAYMENT_TIMEOUT_MINUTES);
        return reservationRepository.findOverdueIds(ReservationStatus.PENDING, limit);
    }

    @Transactional
    public boolean expire(Long reservationId) {
        LocalDateTime now = reservationPolicy.now();
        Reservation reservation = reservationRepository.findByIdForUpdate(reservationId).orElse(null);
        if (reservation == null
                || reservation.getStatus() != ReservationStatus.PENDING
                || !reservationPolicy.isPaymentExpired(reservation.getReservedAt(), now)) {
            return false;
        }
        reservation.cancel(now);
        return true;
    }
}

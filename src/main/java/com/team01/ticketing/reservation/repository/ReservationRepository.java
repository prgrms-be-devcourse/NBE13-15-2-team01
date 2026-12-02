package com.team01.ticketing.reservation.repository;

import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    // 회원의 예매 목록, 정렬과 페이지 위치는 Pageable로 받음
    Page<Reservation> findByMemberId(Long memberId, Pageable pageable);

    Page<Reservation> findByMemberIdAndStatus(Long memberId, ReservationStatus status, Pageable pageable);

    Optional<Reservation> findByMemberIdAndId(Long memberId, Long id);
}

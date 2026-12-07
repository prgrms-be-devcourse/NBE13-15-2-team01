package com.team01.ticketing.reservation.repository;

import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    boolean existsByScheduleId(Long scheduleId);

    // 회원의 예매 목록, 정렬과 페이지 위치는 Pageable로 받음
    Page<Reservation> findByMemberId(Long memberId, Pageable pageable);

    Page<Reservation> findByMemberIdAndStatus(Long memberId, ReservationStatus status, Pageable pageable);

    Optional<Reservation> findByMemberIdAndId(Long memberId, Long id);

    // 내 예매 한 건 잠금 조회 (결제와 취소가 같은 예매를 동시에 바꾸지 않도록)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.memberId = :memberId and r.id = :id")
    Optional<Reservation> findByMemberIdAndIdForUpdate(@Param("memberId") Long memberId, @Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") Long id);

    @Query("select r.id from Reservation r where r.status = :status and r.reservedAt <= :limit order by r.id")
    List<Long> findOverdueIds(@Param("status") ReservationStatus status, @Param("limit") LocalDateTime limit);
}

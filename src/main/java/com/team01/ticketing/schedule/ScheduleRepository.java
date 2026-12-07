package com.team01.ticketing.schedule;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface ScheduleRepository extends JpaRepository<Schedule, Long> {

    List<Schedule> findAllByPerformanceIdOrderByStartAtAscIdAsc(Long performanceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Schedule> findByIdAndPerformanceId(Long id, Long performanceId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Schedule> findForBookingById(Long id);
}

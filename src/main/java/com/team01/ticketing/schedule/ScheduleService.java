package com.team01.ticketing.schedule;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.performance.PerformanceRepository;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import com.team01.ticketing.seat.Seat;
import com.team01.ticketing.seat.SeatRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduleService {

    private final PerformanceRepository performanceRepository;
    private final ScheduleRepository scheduleRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;

    ScheduleService(PerformanceRepository performanceRepository, ScheduleRepository scheduleRepository,
                           SeatRepository seatRepository, ReservationRepository reservationRepository) {
        this.performanceRepository = performanceRepository;
        this.scheduleRepository = scheduleRepository;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
    }

    @Transactional(readOnly = true)
    public List<Schedule> getSchedules(Long performanceId) {
        requirePerformance(performanceId);
        return scheduleRepository.findAllByPerformanceIdOrderByStartAtAscIdAsc(performanceId);
    }

    public Schedule getSchedule(Long scheduleId) {
        return scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
    }

    public List<Schedule> getSchedulesByIds(Collection<Long> scheduleIds){
        return scheduleRepository.findAllById(scheduleIds);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Schedule getScheduleForBooking(Long scheduleId) {
        return scheduleRepository.findForBookingById(scheduleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
    }

    @Transactional
    public Schedule updateSchedule(Long performanceId, Long scheduleId, ScheduleUpdateRequest request) {
        Schedule schedule = getScheduleForManagement(performanceId, scheduleId);
        var startAt = request.startAt().withNano(0);
        if (!schedule.getStartAt().equals(startAt)) requireNoReservations(scheduleId);
        schedule.update(startAt, request.status());
        return schedule;
    }

    @Transactional
    public void deleteSchedule(Long performanceId, Long scheduleId) {
        Schedule schedule = getScheduleForManagement(performanceId, scheduleId);
        requireNoReservations(scheduleId);
        seatRepository.deleteAllForSchedule(scheduleId);
        scheduleRepository.delete(schedule);
    }

    private Schedule getScheduleForManagement(Long performanceId, Long scheduleId) {
        return scheduleRepository.findByIdAndPerformanceId(scheduleId, performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
    }

    private void requireNoReservations(Long scheduleId) {
        if (reservationRepository.existsByScheduleId(scheduleId)) {
            throw new BusinessException(ErrorCode.SCHEDULE_HAS_RESERVATIONS);
        }
    }

    @Transactional
    public Schedule createSchedule(Long performanceId, ScheduleCreateRequest request) {
        requirePerformance(performanceId);
        Schedule schedule = scheduleRepository.save(
                new Schedule(performanceId, request.startAt().withNano(0), request.status()));
        if (request.seatLayout() != null) {
            createSeats(schedule.getId(), request.seatLayout());
        }
        return schedule;
    }

    private void createSeats(Long scheduleId, ScheduleCreateRequest.SeatLayout layout) {
        List<Seat> seats = new ArrayList<>(layout.rows() * layout.seatsPerRow());
        String grade = layout.grade().strip();
        for (int row = 0; row < layout.rows(); row++) {
            String rowName = String.valueOf((char) ('A' + row));
            for (int number = 1; number <= layout.seatsPerRow(); number++) {
                seats.add(new Seat(scheduleId, rowName + number, grade, layout.price()));
            }
        }
        seatRepository.saveAll(seats);
    }

    private void requirePerformance(Long performanceId) {
        if (!performanceRepository.existsById(performanceId)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND);
        }
    }
}

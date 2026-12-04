package com.team01.ticketing.seat;

import com.team01.ticketing.reservation.service.ReservedSeatService;
import com.team01.ticketing.schedule.Schedule;
import com.team01.ticketing.schedule.ScheduleService;
import com.team01.ticketing.schedule.ScheduleStatus;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class SeatService {

    private final ScheduleService scheduleService;
    private final SeatRepository seatRepository;
    private final ReservedSeatService reservedSeatService;

    SeatService(ScheduleService scheduleService, SeatRepository seatRepository,
                ReservedSeatService reservedSeatService) {
        this.scheduleService = scheduleService;
        this.seatRepository = seatRepository;
        this.reservedSeatService = reservedSeatService;
    }

    @Transactional(readOnly = true)
    public List<Seat> getSeats(Long scheduleId) {
        Schedule schedule = scheduleService.getSchedule(scheduleId);
        List<Seat> seats = seatRepository.findAllByScheduleIdOrderByIdAsc(scheduleId);
        Set<Long> reservedSeatIds = reservedSeatService.getReservedSeatIds(scheduleId);

        for (Seat seat : seats) {
            boolean reserved = reservedSeatIds.contains(seat.getId());
            seat.setAvailable(schedule.getStatus() == ScheduleStatus.OPEN && !reserved);
        }
        return seats;
    }
}

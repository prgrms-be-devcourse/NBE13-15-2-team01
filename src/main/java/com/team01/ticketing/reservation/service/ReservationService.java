package com.team01.ticketing.reservation.service;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.member.service.MemberService;
import com.team01.ticketing.performance.Performance;
import com.team01.ticketing.performance.PerformanceService;
import com.team01.ticketing.reservation.dto.*;
import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationSeat;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import com.team01.ticketing.reservation.repository.ReservationSeatRepository;
import com.team01.ticketing.schedule.Schedule;
import com.team01.ticketing.schedule.ScheduleService;
import com.team01.ticketing.seat.Seat;
import com.team01.ticketing.seat.SeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationService {

    // MySQL 에러 코드: UNIQUE 중복 (예매 저장 시 걸릴 수 있는 UNIQUE는 active_seat_id 하나)
    private static final int MYSQL_DUPLICATE_KEY = 1062;
    // 내 예매 목록: 한 페이지 10개, 최대 10페이지(최근 100건)
    private static final int MY_RESERVATIONS_PAGE_SIZE = 10;
    public static final int MY_RESERVATIONS_MAX_PAGES = 10;
    // 예매 시각 최신순, 같으면 나중에 생긴 순
    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "reservedAt", "id");

    private final ReservationRepository reservationRepository;
    private final ReservationSeatRepository reservationSeatRepository;
    private final ScheduleService scheduleService;
    private final SeatRepository seatRepository;
    private final ReservationPolicy reservationPolicy;
    private final PerformanceService performanceService;
    private final MemberService memberService;

    @Transactional
    public ReservationResponse reserve(Long memberId, ReservationCreateRequest request) {
        LocalDateTime now = reservationPolicy.now();
        Long scheduleId = request.scheduleId();
        List<Long> seatIds = request.seatIds();

        validateNoDuplicateSeats(seatIds);
        // 트랜잭션의 첫 조회여야 앞 요청이 저장한 좌석까지 세어짐
        memberService.lockMember(memberId);
        validateBookable(scheduleId, now);
        List<Seat> seats = findSeatsOfSchedule(scheduleId, seatIds);
        validateTicketLimit(memberId, scheduleId, seatIds.size());
        validateSeatsNotReserved(seatIds);

        Reservation reservation = saveReservation(memberId, scheduleId, seatIds, now);

        return ReservationResponse.of(reservation, seats);
    }

    // 내 예매 목록: status가 null이면 전체, 있으면 그 상태만
    public PageResponse<MyReservationResponse> getMyReservations(Long memberId, ReservationStatus status, int page) {
        Pageable pageable = PageRequest.of(page, MY_RESERVATIONS_PAGE_SIZE, LATEST_FIRST);
        Page<Reservation> reservations = (status == null)
                ? reservationRepository.findByMemberId(memberId, pageable)
                : reservationRepository.findByMemberIdAndStatus(memberId, status, pageable);
        return PageResponse.from(toMyReservationResponses(reservations), MY_RESERVATIONS_MAX_PAGES);
    }

    // 내 예매 상세
    public MyReservationDetailResponse getMyReservationDetail(Long memberId, Long reservationId) {
        Reservation reservation = findMyReservation(memberId, reservationId);
        Schedule schedule = scheduleService.getSchedule(reservation.getScheduleId());
        return toDetailResponse(reservation, schedule);
    }

    // 내 예매 취소 (공연 시작 전까지)
    @Transactional
    public MyReservationDetailResponse cancelMyReservation(Long memberId, Long reservationId) {
        Reservation reservation = findMyReservationForUpdate(memberId, reservationId);
        Schedule schedule = scheduleService.getSchedule(reservation.getScheduleId());
        LocalDateTime now = reservationPolicy.now();
        validateCancellable(schedule, now);
        reservation.cancel(now);
        return toDetailResponse(reservation, schedule);
    }

    // 같은 좌석 중복 선택: API 요청은 DTO(@UniqueElements)가 먼저 거름. 컨트롤러 외 호출 대비 안전장치
    private void validateNoDuplicateSeats(List<Long> seatIds) {
        if (new HashSet<>(seatIds).size() != seatIds.size()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
    }

    // 회차: 없으면 404(ScheduleService), 마감이나 시작 후면 409
    private void validateBookable(Long scheduleId, LocalDateTime now) {
        Schedule schedule = scheduleService.getScheduleForBooking(scheduleId);
        if (!reservationPolicy.isBookable(schedule, now)) {
            throw new BusinessException(ErrorCode.SCHEDULE_NOT_BOOKABLE);
        }
    }

    // 이 회차 좌석 중 요청한 것만 조회. 개수가 다르면 없는 좌석이나 다른 회차 좌석이 섞인 것
    private List<Seat> findSeatsOfSchedule(Long scheduleId, List<Long> seatIds) {
        List<Seat> seats = seatRepository.findAllByScheduleIdAndIdInOrderByIdAsc(scheduleId, seatIds);
        if (seats.size() != seatIds.size()) {
            throw new BusinessException(ErrorCode.SEAT_NOT_FOUND);
        }
        return seats;
    }

    // 이 회원이 이 회차에 이미 예매 중인 좌석 + 이번 요청 좌석이 최대 매수를 넘으면 거절
    private void validateTicketLimit(Long memberId, Long scheduleId, int requestCount) {
        long reservedCount = reservationSeatRepository
                .countByMemberIdAndScheduleIdAndActiveSeatIdIsNotNull(memberId, scheduleId);
        if (!reservationPolicy.isWithinTicketLimit(reservedCount, requestCount)) {
            throw new BusinessException(ErrorCode.TICKET_LIMIT_EXCEEDED);
        }
    }

    // 공연 시작 후면 409
    private void validateCancellable(Schedule schedule, LocalDateTime now) {
        if (!reservationPolicy.isCancellable(schedule, now)) {
            throw new BusinessException(ErrorCode.CANCEL_NOT_ALLOWED);
        }
    }

    // 이미 예매된 좌석: 먼저 확인 (대부분 여기서 걸러짐)
    private void validateSeatsNotReserved(List<Long> seatIds) {
        if (reservationSeatRepository.existsByActiveSeatIdIn(seatIds)) {
            throw new BusinessException(ErrorCode.SEAT_ALREADY_RESERVED);
        }
    }

    private Reservation saveReservation(Long memberId, Long scheduleId, List<Long> seatIds, LocalDateTime now) {

        Reservation reservation = Reservation.create(memberId, scheduleId, seatIds, now);

        try {
            return reservationRepository.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException e) {
            if (isSeatAlreadyReserved(e)) {
                throw new BusinessException(ErrorCode.SEAT_ALREADY_RESERVED);
            }
            throw e;
        }
    }

    // 예매 저장 시 걸릴 수 있는 UNIQUE는 active_seat_id 하나라서 MySQL 중복 키(1062)면 이미 예매된 좌석
    private boolean isSeatAlreadyReserved(DataIntegrityViolationException e) {
        return e.getMostSpecificCause() instanceof SQLException sqlException
                && sqlException.getErrorCode() == MYSQL_DUPLICATE_KEY;
    }

    // 예매 목록에 공연명, 일시, 좌석 정보를 붙여 응답으로 변환 (회차, 공연, 좌석은 종류별로 한 번에 조회)
    private Page<MyReservationResponse> toMyReservationResponses(Page<Reservation> reservations) {
        Set<Long> scheduleIds = reservations.stream()
                .map(Reservation::getScheduleId)
                .collect(Collectors.toSet());
        Map<Long, Schedule> schedules = scheduleService.getSchedulesByIds(scheduleIds).stream()
                .collect(Collectors.toMap(Schedule::getId, schedule -> schedule));

        Set<Long> performanceIds = schedules.values().stream()
                .map(Schedule::getPerformanceId)
                .collect(Collectors.toSet());
        Map<Long, Performance> performances = performanceService.getPerformancesByIds(performanceIds).stream()
                .collect(Collectors.toMap(Performance::getId, performance -> performance));

        Set<Long> seatIds = reservations.stream()
                .flatMap(reservation -> reservation.getSeats().stream())
                .map(ReservationSeat::getSeatId)
                .collect(Collectors.toSet());
        Map<Long, Seat> seats = seatRepository.findAllById(seatIds).stream()
                .collect(Collectors.toMap(Seat::getId, seat -> seat));

        return reservations.map(reservation -> {
            Schedule schedule = schedules.get(reservation.getScheduleId());
            List<Seat> seatsOfReservation = reservation.getSeats().stream()
                    .map(reservationSeat -> seats.get(reservationSeat.getSeatId()))
                    .toList();
            return MyReservationResponse.of(reservation, schedule, performances.get(schedule.getPerformanceId()), seatsOfReservation);
        });
    }

    // 번호로 내 예매 한 건 조회 (없거나 남의 예매 번호면 404)
    private Reservation findMyReservation(Long memberId, Long reservationId) {
        return reservationRepository.findByMemberIdAndId(memberId, reservationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESERVATION_NOT_FOUND));
    }

    // 번호로 내 예매 한 건을 잠가서 조회 (없거나 남의 예매 번호면 404)
    private Reservation findMyReservationForUpdate(Long memberId, Long reservationId) {
        return reservationRepository.findByMemberIdAndIdForUpdate(memberId, reservationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESERVATION_NOT_FOUND));
    }

    // 예매에 공연, 좌석 정보를 붙여 상세 응답으로 변환
    private MyReservationDetailResponse toDetailResponse(Reservation reservation, Schedule schedule) {
        Performance performance = performanceService.getPerformance(schedule.getPerformanceId());
        List<Long> seatIds = reservation.getSeats().stream()
                .map(ReservationSeat::getSeatId)
                .toList();
        List<Seat> seats = seatRepository.findAllById(seatIds);

        return MyReservationDetailResponse.of(reservation, schedule, performance, seats);
    }
}

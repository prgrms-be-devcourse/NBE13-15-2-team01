package com.team01.ticketing.reservation;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.member.service.MemberService;
import com.team01.ticketing.performance.Performance;
import com.team01.ticketing.performance.PerformanceService;
import com.team01.ticketing.reservation.dto.MyReservationDetailResponse;
import com.team01.ticketing.reservation.dto.MyReservationResponse;
import com.team01.ticketing.reservation.dto.ReservationCreateRequest;
import com.team01.ticketing.reservation.dto.ReservationResponse;
import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import com.team01.ticketing.reservation.repository.ReservationSeatRepository;
import com.team01.ticketing.reservation.service.ReservationPolicy;
import com.team01.ticketing.reservation.service.ReservationService;
import com.team01.ticketing.schedule.Schedule;
import com.team01.ticketing.schedule.ScheduleService;
import com.team01.ticketing.schedule.ScheduleStatus;
import com.team01.ticketing.seat.Seat;
import com.team01.ticketing.seat.SeatRepository;
import com.team01.ticketing.support.TestClocks;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;

import java.sql.SQLIntegrityConstraintViolationException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReservationServiceTest {

    // 기준 시각 12/1 12:00, 공연 12/8 19:00: 예매 오픈(12/1 00:00) 이후이고 시작 전이라 예매 가능
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final LocalDateTime SHOW_START = LocalDateTime.of(2026, 12, 8, 19, 0);
    private static final Long MEMBER = 1L;
    private static final Long PERFORMANCE = 100L;
    private static final String PERFORMANCE_TITLE = "테스트 공연";
    private static final String VENUE_NAME = "테스트 공연장";
    private static final String POSTER_URL = "poster.jpg";
    private static final Long RESERVATION = 1000L;
    private static final Long SCHEDULE = 10L;
    private static final int VIP_PRICE = 150000;
    private static final int R_PRICE = 110000;

    @Mock
    ReservationRepository reservationRepository;
    @Mock
    ReservationSeatRepository reservationSeatRepository;
    @Mock
    ScheduleService scheduleService;
    @Mock
    SeatRepository seatRepository;
    @Mock
    PerformanceService performanceService;
    @Mock
    MemberService memberService;

    ReservationService reservationService;

    @BeforeEach
    void setUp() {
        // 정책은 가짜가 아니라 고정 시계를 넣은 진짜 객체 (실제 시각 규칙 그대로 적용)
        reservationService = new ReservationService(
                reservationRepository, reservationSeatRepository, scheduleService, seatRepository,
                new ReservationPolicy(TestClocks.fixedAt(NOW)), performanceService, memberService);
    }

    @Test
    @DisplayName("열린 회차의 좌석을 예매하면 결제 대기 상태로 저장되고 좌석과 총액을 돌려준다")
    void reserveSuccess() {
        givenSchedule(ScheduleStatus.OPEN);
        givenSeats(rSeat(2L), vipSeat(1L)); // 조회 결과를 일부러 역순으로 둬서 응답 정렬 확인
        given(reservationRepository.saveAndFlush(any(Reservation.class))).willAnswer(inv -> inv.getArgument(0));

        ReservationResponse response = reserve(2L, 1L);

        assertThat(response.status()).isEqualTo(ReservationStatus.PENDING);
        assertThat(response.seats()).extracting(ReservationResponse.SeatResponse::seatId).containsExactly(1L, 2L);
        assertThat(response.totalPrice()).isEqualTo(VIP_PRICE + R_PRICE);
        then(reservationRepository).should().saveAndFlush(any(Reservation.class));
    }

    @Test
    @DisplayName("같은 좌석을 중복으로 선택하면 회차 조회 전에 실패한다")
    void duplicateSeatIds() {
        BusinessException e = assertThrows(BusinessException.class, () -> reserve(1L, 1L));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
        then(scheduleService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("예매할 수 없는 회차면 좌석 조회와 저장 없이 실패한다")
    void notBookableSchedule() {
        givenSchedule(ScheduleStatus.CLOSED);

        BusinessException e = assertThrows(BusinessException.class, () -> reserve(1L));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SCHEDULE_NOT_BOOKABLE);
        then(seatRepository).shouldHaveNoInteractions();
        then(reservationRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("이 회차에 없는 좌석이 포함되면 예매할 수 없다")
    void seatNotFound() {
        givenSchedule(ScheduleStatus.OPEN);
        givenSeats(vipSeat(1L));

        BusinessException e = assertThrows(BusinessException.class, () -> reserve(1L, 99L));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_FOUND);
    }

    @Test
    @DisplayName("이 회차에 이미 예매 중인 좌석과 합쳐 최대 매수(3석)를 넘으면 예매된 좌석 확인과 저장 없이 실패한다")
    void ticketLimitExceeded() {
        givenBookableScheduleAndSeat();
        given(reservationSeatRepository.countByMemberIdAndScheduleIdAndActiveSeatIdIsNotNull(MEMBER, SCHEDULE))
                .willReturn(3L);

        BusinessException e = assertThrows(BusinessException.class, () -> reserve(1L));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TICKET_LIMIT_EXCEEDED);
        then(reservationSeatRepository).should(never()).existsByActiveSeatIdIn(any());
        then(reservationRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("이미 예매된 좌석이 있으면 저장 전에 실패한다")
    void seatAlreadyReservedBeforeSave() {
        givenBookableScheduleAndSeat();
        given(reservationSeatRepository.existsByActiveSeatIdIn(any())).willReturn(true);

        BusinessException e = assertThrows(BusinessException.class, () -> reserve(1L));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_ALREADY_RESERVED);
        then(reservationRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("동시 예매로 저장 중 중복 키(1062)가 나면 이미 예매된 좌석 예외로 바꿔 던진다")
    void seatAlreadyReservedOnSave() {
        givenBookableScheduleAndSeat();
        given(reservationRepository.saveAndFlush(any(Reservation.class))).willThrow(integrityViolation(1062));

        BusinessException e = assertThrows(BusinessException.class, () -> reserve(1L));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_ALREADY_RESERVED);
    }

    @Test
    @DisplayName("중복 키가 아닌 제약 위반(1452)은 변환하지 않고 공통 예외 처리로 넘긴다")
    void otherIntegrityViolation() {
        givenBookableScheduleAndSeat();
        given(reservationRepository.saveAndFlush(any(Reservation.class))).willThrow(integrityViolation(1452));

        assertThrows(DataIntegrityViolationException.class, () -> reserve(1L));
    }

    @Test
    @DisplayName("내 예매 목록의 각 예매는 공연명, 일시, 좌석, 총액, 예매 상태, 예매 시각을 담아 돌려준다")
    void myReservationsContent() {
        givenMyReservation(Reservation.create(MEMBER, SCHEDULE, List.of(2L, 1L), NOW), rSeat(2L), vipSeat(1L));

        MyReservationResponse item = reservationService.getMyReservations(MEMBER, null, 0).content().get(0);

        assertThat(item.status()).isEqualTo(ReservationStatus.PENDING);
        assertThat(item.reservedAt()).isEqualTo(NOW);
        assertThat(item.performanceId()).isEqualTo(PERFORMANCE);
        assertThat(item.performanceTitle()).isEqualTo(PERFORMANCE_TITLE);
        assertThat(item.scheduleId()).isEqualTo(SCHEDULE);
        assertThat(item.startAt()).isEqualTo(SHOW_START);
        assertThat(item.seats()).extracting(ReservationResponse.SeatResponse::seatId).containsExactly(1L, 2L);
        assertThat(item.totalPrice()).isEqualTo(VIP_PRICE + R_PRICE);
    }

    @Test
    @DisplayName("상태 없이 조회하면 전체 예매를 조회한다")
    void myReservationsAllWhenNoStatus() {
        given(reservationRepository.findByMemberId(eq(MEMBER), any(Pageable.class))).willReturn(Page.empty());

        reservationService.getMyReservations(MEMBER, null, 0);

        then(reservationRepository).should().findByMemberId(eq(MEMBER), any(Pageable.class));
        then(reservationRepository).should(never()).findByMemberIdAndStatus(any(), any(), any());
    }

    @Test
    @DisplayName("상태를 지정하면 그 상태의 예매만 조회한다")
    void myReservationsOnlyGivenStatus() {
        given(reservationRepository.findByMemberIdAndStatus(eq(MEMBER), eq(ReservationStatus.CANCELED), any(Pageable.class)))
                .willReturn(Page.empty());

        reservationService.getMyReservations(MEMBER, ReservationStatus.CANCELED, 0);

        then(reservationRepository).should()
                .findByMemberIdAndStatus(eq(MEMBER), eq(ReservationStatus.CANCELED), any(Pageable.class));
        then(reservationRepository).should(never()).findByMemberId(any(), any());
    }

    @Test
    @DisplayName("예매는 최신순으로 10개 단위로 요청한다")
    void myReservationsLatestFirstByTen() {
        Pageable pageable = requestedPageable(0);

        assertThat(pageable.getPageSize()).isEqualTo(10);
        assertThat(pageable.getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "reservedAt", "id"));
    }

    @Test
    @DisplayName("요청한 페이지 번호를 그대로 넘긴다")
    void myReservationsPassesPageNumber() {
        assertThat(requestedPageable(3).getPageNumber()).isEqualTo(3);
    }

    private ReservationResponse reserve(Long... seatIds) {
        return reservationService.reserve(MEMBER, new ReservationCreateRequest(SCHEDULE, List.of(seatIds)));
    }

    private void givenBookableScheduleAndSeat() {
        givenSchedule(ScheduleStatus.OPEN);
        givenSeats(vipSeat(1L));
    }

    @Test
    @DisplayName("내 예매 상세는 공연명, 공연장, 포스터, 일시, 좌석, 총액, 예매 상태를 담아 돌려준다")
    void myReservationDetail() {
        givenMyReservation(Reservation.create(MEMBER, SCHEDULE, List.of(2L, 1L), NOW),
                rSeat(2L), vipSeat(1L)); // 좌석 조회 결과를 일부러 역순으로 둬서 응답 정렬 확인

        MyReservationDetailResponse response = reservationService.getMyReservationDetail(MEMBER, RESERVATION);

        assertThat(response.status()).isEqualTo(ReservationStatus.PENDING);
        assertThat(response.performanceTitle()).isEqualTo(PERFORMANCE_TITLE);
        assertThat(response.venueName()).isEqualTo(VENUE_NAME);
        assertThat(response.posterUrl()).isEqualTo(POSTER_URL);
        assertThat(response.startAt()).isEqualTo(SHOW_START);
        assertThat(response.seats()).extracting(ReservationResponse.SeatResponse::seatId).containsExactly(1L, 2L);
        assertThat(response.totalPrice()).isEqualTo(VIP_PRICE + R_PRICE);
    }

    @Test
    @DisplayName("조회한 예매가 내 예매가 아니면 회차 조회 없이 RESERVATION_NOT_FOUND")
    void myReservationDetailNotFound() {
        given(reservationRepository.findByMemberIdAndId(MEMBER, RESERVATION)).willReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class,
                () -> reservationService.getMyReservationDetail(MEMBER, RESERVATION));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_NOT_FOUND);
        then(scheduleService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("공연 시작 전이면 내 예매를 취소하고 취소 상태와 취소 일시를 돌려준다")
    void cancelMyReservation() {
        givenMyReservation(Reservation.create(MEMBER, SCHEDULE, List.of(1L), NOW), vipSeat(1L));

        MyReservationDetailResponse response = reservationService.cancelMyReservation(MEMBER, RESERVATION);

        assertThat(response.status()).isEqualTo(ReservationStatus.CANCELED);
        assertThat(response.canceledAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("공연이 시작했으면 CANCEL_NOT_ALLOWED이고 예매는 그대로 유지된다")
    void cancelAfterStart() {
        Reservation reservation = Reservation.create(MEMBER, SCHEDULE, List.of(1L), NOW);
        givenMyReservation(reservation, vipSeat(1L));
        givenStartedSchedule();

        BusinessException e = assertThrows(BusinessException.class,
                () -> reservationService.cancelMyReservation(MEMBER, RESERVATION));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CANCEL_NOT_ALLOWED);
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.PENDING);
    }

    @Test
    @DisplayName("이미 취소한 예매면 RESERVATION_ALREADY_CANCELED")
    void cancelAlreadyCanceled() {
        Reservation reservation = Reservation.create(MEMBER, SCHEDULE, List.of(1L), NOW);
        reservation.cancel(NOW);
        givenMyReservation(reservation, vipSeat(1L));

        BusinessException e = assertThrows(BusinessException.class,
                () -> reservationService.cancelMyReservation(MEMBER, RESERVATION));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_ALREADY_CANCELED);
    }

    @Test
    @DisplayName("결제 대기 중인 예매 상세는 결제 마감 시각(예매 후 15분)을 돌려준다")
    void pendingDetailHasPaymentDeadline() {
        givenMyReservation(Reservation.create(MEMBER, SCHEDULE, List.of(1L), NOW), vipSeat(1L));

        MyReservationDetailResponse response = reservationService.getMyReservationDetail(MEMBER, RESERVATION);

        assertThat(response.expiresAt()).isEqualTo(NOW.plusMinutes(15));
    }

    @Test
    @DisplayName("결제가 끝난 예매 상세에는 결제 마감 시각이 없다")
    void confirmedDetailHasNoPaymentDeadline() {
        Reservation reservation = Reservation.create(MEMBER, SCHEDULE, List.of(1L), NOW);
        reservation.confirm();
        givenMyReservation(reservation, vipSeat(1L));

        MyReservationDetailResponse response = reservationService.getMyReservationDetail(MEMBER, RESERVATION);

        assertThat(response.expiresAt()).isNull();
    }

    // 예매 생성은 회차 상태를 보므로 상태를 더해서 깔아 둠
    private void givenSchedule(ScheduleStatus status) {
        Schedule schedule = schedule();
        given(schedule.getStatus()).willReturn(status);
        given(scheduleService.getSchedule(SCHEDULE)).willReturn(schedule);
    }

    // 시작 시각이 지금(NOW)인 회차로 덮어씀
    private void givenStartedSchedule() {
        Schedule schedule = schedule();
        given(schedule.getStartAt()).willReturn(NOW);
        given(scheduleService.getSchedule(SCHEDULE)).willReturn(schedule);
    }

    private void givenSeats(Seat... seats) {
        given(seatRepository.findAllByScheduleIdAndIdInOrderByIdAsc(any(), any())).willReturn(List.of(seats));
    }

    private Seat vipSeat(Long id) {
        return seat(id, "VIP", VIP_PRICE);
    }

    private Seat rSeat(Long id) {
        return seat(id, "R", R_PRICE);
    }

    private Seat seat(Long id, String grade, int price) {
        Seat seat = mock(Seat.class);
        given(seat.getId()).willReturn(id);
        given(seat.getScheduleId()).willReturn(SCHEDULE);
        given(seat.getSeatName()).willReturn("A" + id);
        given(seat.getGrade()).willReturn(grade);
        given(seat.getPrice()).willReturn(price);
        return seat;
    }

    // 상태 없이 page를 요청 했을 때 리포지토리에 실제로 넘어간 페이지 요청을 꺼냄
    private Pageable requestedPageable(int page) {
        given(reservationRepository.findByMemberId(eq(MEMBER), any(Pageable.class))).willReturn(Page.empty());

        reservationService.getMyReservations(MEMBER, null, page);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        then(reservationRepository).should().findByMemberId(eq(MEMBER), pageable.capture());
        return pageable.getValue();
    }

    // 회원의 예매 목록과, 그 예매의 회차, 공연, 좌석 조회 결과를 깔아 둠 (목록 조회, 번호 조회 어느 쪽으로 꺼내도 나옴)
    private void givenMyReservation(Reservation reservation, Seat... seats) {
        Schedule schedule = schedule();
        Performance performance = performance();
        given(reservationRepository.findByMemberId(eq(MEMBER), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(reservation)));
        given(reservationRepository.findByMemberIdAndId(MEMBER, RESERVATION)).willReturn(Optional.of(reservation));
        given(reservationRepository.findByMemberIdAndIdForUpdate(MEMBER, RESERVATION)).willReturn(Optional.of(reservation));
        given(scheduleService.getSchedulesByIds(any())).willReturn(List.of(schedule));
        given(scheduleService.getSchedule(SCHEDULE)).willReturn(schedule);
        given(performanceService.getPerformancesByIds(any())).willReturn(List.of(performance));
        given(performanceService.getPerformance(PERFORMANCE)).willReturn(performance);
        given(seatRepository.findAllById(any())).willReturn(List.of(seats));
    }
    
    // 가짜 만들기. 안에서 given을 쓰므로 다른 given의 willReturn(...) 안에서 바로 부르면 Mockito 오류
    private Schedule schedule() {
        Schedule schedule = mock(Schedule.class);
        given(schedule.getId()).willReturn(SCHEDULE);
        given(schedule.getPerformanceId()).willReturn(PERFORMANCE);
        given(schedule.getStartAt()).willReturn(SHOW_START);
        return schedule;
    }

    private Performance performance() {
        Performance performance = mock(Performance.class);
        given(performance.getId()).willReturn(PERFORMANCE);
        given(performance.getTitle()).willReturn(PERFORMANCE_TITLE);
        given(performance.getVenueName()).willReturn(VENUE_NAME);
        given(performance.getPosterUrl()).willReturn(POSTER_URL);
        return performance;
    }

    // 실제 MySQL처럼 원인(cause)에 SQL 예외와 에러 코드를 담음 (23000: 표준 무결성 위반, 뒤 숫자: MySQL 코드)
    private DataIntegrityViolationException integrityViolation(int mysqlErrorCode) {
        return new DataIntegrityViolationException("integrity violation",
                new SQLIntegrityConstraintViolationException("constraint fails", "23000", mysqlErrorCode));
    }
}

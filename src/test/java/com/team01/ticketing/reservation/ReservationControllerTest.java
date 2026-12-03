package com.team01.ticketing.reservation;

import com.team01.ticketing.global.security.JwtService;
import com.team01.ticketing.member.entity.Role;
import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import com.team01.ticketing.support.TestClocks;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/sql/reservation-fixture.sql")
class ReservationControllerTest {

    // 현재 시각 12/1 12:00 → 12/8 회차들은 예매 오픈(12/1 00:00) 지남 + 시작 전
    // 회차 1(OPEN)은 예매 가능, 회차 2는 마감(CLOSED) 상태로만 막힘
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final Long MEMBER_ID = 1L;
    private static final Long OTHER_MEMBER_ID = 2L;

    // 스프링이 만드는 예매 정책에 고정 시계가 들어가도록 Clock 빈을 교체 (이 클래스에만 적용, 다른 통합 테스트는 실제 시계 그대로)
    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock testClock() {
            return TestClocks.fixedAt(NOW);
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JwtService jwtService;
    @Autowired
    ReservationRepository reservationRepository;

    String accessToken;

    @BeforeEach
    void setUp() {
        // 진짜 로그인처럼 JWT 필터를 통과할 access 토큰 발급
        accessToken = jwtService.createAccess(MEMBER_ID, Role.USER);
    }

    @Test
    @DisplayName("예매에 성공하면 201과 좌석 ID 순 예매 정보를 돌려주고, 토큰의 회원으로 저장된다")
    void reserveSuccess() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [2, 1]}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.seats[0].seatId").value(1))
                .andExpect(jsonPath("$.seats[1].seatId").value(2))
                .andExpect(jsonPath("$.totalPrice").value(260000));

        assertThat(reservationRepository.findAll())
                .extracting(Reservation::getMemberId)
                .containsExactly(MEMBER_ID);
    }

    @Test
    @DisplayName("이미 예매된 좌석이 하나라도 있으면 전체 실패하고 409 SEAT_ALREADY_RESERVED")
    void seatAlreadyReserved() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1]}
                """).andExpect(status().isCreated());

        reserve("""
                {"scheduleId": 1, "seatIds": [1, 2]}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEAT_ALREADY_RESERVED"));
    }

    @Test
    @DisplayName("마감된 회차를 예매하면 409 SCHEDULE_NOT_BOOKABLE")
    void closedSchedule() throws Exception {
        reserve("""
                {"scheduleId": 2, "seatIds": [3]}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_NOT_BOOKABLE"));
    }

    @Test
    @DisplayName("다른 회차의 좌석을 섞으면 404 SEAT_NOT_FOUND")
    void seatOfOtherSchedule() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1, 3]}
                """)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SEAT_NOT_FOUND"));
    }

    @Test
    @DisplayName("좌석을 선택하지 않으면 400 VALIDATION_ERROR, 좌석 입력 오류를 알려준다")
    void emptySeats() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": []}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.seatIds").exists());
    }

    @Test
    @DisplayName("같은 좌석을 중복으로 선택하면 400 VALIDATION_ERROR, 중복 선택 안내 메시지를 준다")
    void duplicateSeats() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1, 1]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.seatIds").value("같은 좌석을 중복으로 선택할 수 없습니다."));
    }

    @Test
    @DisplayName("이 회차에 이미 예매한 좌석과 합쳐 최대 매수(3석)를 넘으면 409 TICKET_LIMIT_EXCEEDED")
    void ticketLimitExceeded() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1, 2]}
                """).andExpect(status().isCreated());

        reserve("""
                {"scheduleId": 1, "seatIds": [4, 5]}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TICKET_LIMIT_EXCEEDED"));
    }

    @Test
    @DisplayName("한 번에 4석 이상 선택하면 400 VALIDATION_ERROR, 좌석 입력 오류를 알려준다")
    void tooManySeats() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1, 2, 4, 5]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.seatIds").exists());
    }

    @Test
    @DisplayName("회차를 선택하지 않으면 400 VALIDATION_ERROR, 회차 입력 오류를 알려준다")
    void missingScheduleId() throws Exception {
        reserve("""
                {"seatIds": [1]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.scheduleId").exists());
    }

    @Test
    @DisplayName("좌석 ID가 0 이하면 400 VALIDATION_ERROR, 좌석 입력 오류를 알려준다")
    void invalidSeatId() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [0]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.seatIds").exists());
    }

    @Test
    @DisplayName("없는 회차를 예매하면 404 SCHEDULE_NOT_FOUND")
    void scheduleNotFound() throws Exception {
        reserve("""
                {"scheduleId": 999, "seatIds": [1]}
                """)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SCHEDULE_NOT_FOUND"));
    }

    @Test
    @DisplayName("토큰 없이 요청하면 401 UNAUTHORIZED")
    void unauthenticated() throws Exception {
        mvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scheduleId": 1, "seatIds": [1]}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("내 예매 목록을 최신순으로 공연명, 일시, 좌석, 총액과 페이지 정보를 담아 돌려준다")
    void myReservationsContent() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1]}
                """).andExpect(status().isCreated());
        reserve("""
                {"scheduleId": 1, "seatIds": [2]}
                """).andExpect(status().isCreated());

        // 고정 시계라 두 예매의 시각이 같음 → 나중 예매(좌석 2)가 먼저
        myReservations("")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].reservationId").exists())
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].performanceTitle").value("테스트 공연"))
                .andExpect(jsonPath("$.content[0].startAt").value("2026-12-08T14:00:00"))
                .andExpect(jsonPath("$.content[0].seats[0].seatId").value(2))
                .andExpect(jsonPath("$.content[0].totalPrice").value(110000))
                .andExpect(jsonPath("$.content[1].seats[0].seatId").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    @DisplayName("상태를 지정하면 그 상태의 예매만 돌려준다")
    void myReservationsByStatus() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1]}
                """).andExpect(status().isCreated());
        reservationRepository.findAll().get(0).cancel(NOW);
        reservationRepository.flush();
        reserve("""
                {"scheduleId": 1, "seatIds": [2]}
                """).andExpect(status().isCreated());

        myReservations("?status=CANCELED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].status").value("CANCELED"))
                .andExpect(jsonPath("$.content[0].seats[0].seatId").value(1));

        myReservations("?status=CONFIRMED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].seats[0].seatId").value(2));
    }

    @Test
    @DisplayName("페이지 번호가 0~9를 벗어나면 400 VALIDATION_ERROR")
    void myReservationsPageOutOfRange() throws Exception {
        myReservations("?page=10")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        myReservations("?page=-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("없는 상태값으로 조회하면 400 VALIDATION_ERROR")
    void myReservationsInvalidStatus() throws Exception {
        myReservations("?status=ABC")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("토큰 없이 내 예매 목록을 조회하면 401 UNAUTHORIZED")
    void myReservationsUnauthenticated() throws Exception {
        mvc.perform(get("/api/v1/reservations/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("내 예매 상세를 공연명, 공연장, 포스터, 일시, 좌석, 총액과 함께 돌려준다")
    void myReservationDetailContent() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [2, 1]}
                """).andExpect(status().isCreated());
        Long reservationId = reservationRepository.findAll().get(0).getId();

        myReservationDetail(reservationId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.performanceTitle").value("테스트 공연"))
                .andExpect(jsonPath("$.venueName").value("테스트 공연장"))
                .andExpect(jsonPath("$.posterUrl").value("poster.jpg"))
                .andExpect(jsonPath("$.startAt").value("2026-12-08T14:00:00"))
                .andExpect(jsonPath("$.seats[0].seatId").value(1))
                .andExpect(jsonPath("$.seats[1].seatId").value(2))
                .andExpect(jsonPath("$.totalPrice").value(260000));
    }

    @Test
    @DisplayName("취소된 내 예매도 상세를 조회할 수 있고, 취소 일시를 함께 돌려준다")
    void myCanceledReservationDetail() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1]}
                """).andExpect(status().isCreated());
        Reservation reservation = reservationRepository.findAll().get(0);
        reservation.cancel(NOW);
        reservationRepository.flush();

        myReservationDetail(reservation.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"))
                .andExpect(jsonPath("$.canceledAt").value("2026-12-01T12:00:00"));
    }

    @Test
    @DisplayName("없는 예매 번호로 조회하면 404 RESERVATION_NOT_FOUND")
    void myReservationDetailNotFound() throws Exception {
        myReservationDetail(999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("다른 회원의 예매 번호로 조회하면 없는 예매와 똑같이 404 RESERVATION_NOT_FOUND")
    void otherMembersReservationDetail() throws Exception {
        Reservation others = reservationRepository.saveAndFlush(
                Reservation.create(OTHER_MEMBER_ID, 1L, List.of(1L), NOW));

        myReservationDetail(others.getId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("예매 번호가 숫자가 아니면 400 VALIDATION_ERROR")
    void myReservationDetailInvalidId() throws Exception {
        mvc.perform(get("/api/v1/reservations/me/abc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("토큰 없이 내 예매 상세를 조회하면 401 UNAUTHORIZED")
    void myReservationDetailUnauthenticated() throws Exception {
        mvc.perform(get("/api/v1/reservations/me/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("공연 시작 전이면 내 예매를 취소하고 취소 상태와 취소 일시를 돌려준다")
    void cancelBeforeStart() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1]}
                """).andExpect(status().isCreated());
        Long reservationId = reservationRepository.findAll().get(0).getId();

        cancelMyReservation(reservationId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"))
                .andExpect(jsonPath("$.canceledAt").value("2026-12-01T12:00:00"));
    }

    @Test
    @DisplayName("취소한 예매의 좌석은 다시 예매할 수 있다")
    void canceledSeatReservableAgain() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1]}
                """).andExpect(status().isCreated());
        cancelMyReservation(reservationRepository.findAll().get(0).getId()).andExpect(status().isOk());

        reserve("""
                {"scheduleId": 1, "seatIds": [1]}
                """).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("이미 취소한 예매를 다시 취소하면 409 RESERVATION_ALREADY_CANCELED")
    void cancelAlreadyCanceled() throws Exception {
        reserve("""
                {"scheduleId": 1, "seatIds": [1]}
                """).andExpect(status().isCreated());
        Long reservationId = reservationRepository.findAll().get(0).getId();
        cancelMyReservation(reservationId).andExpect(status().isOk());

        cancelMyReservation(reservationId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_ALREADY_CANCELED"));
    }

    @Test
    @DisplayName("다른 회원의 예매는 취소되지 않고 없는 예매와 똑같이 404 RESERVATION_NOT_FOUND")
    void cancelOthersReservation() throws Exception {
        Reservation others = reservationRepository.saveAndFlush(
                Reservation.create(OTHER_MEMBER_ID, 1L, List.of(1L), NOW));

        cancelMyReservation(others.getId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
        assertThat(others.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    @DisplayName("토큰 없이 내 예매를 취소하면 401 UNAUTHORIZED")
    void cancelMyReservationUnauthenticated() throws Exception {
        mvc.perform(patch("/api/v1/reservations/me/1/cancel"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    // 로그인한 회원(토큰)으로 예매 요청
    private ResultActions reserve(String json) throws Exception {
        return mvc.perform(post("/api/v1/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    // 로그인한 회원(토큰)으로 내 예매 목록 조회 (query: "?status=...&page=..." 형태, 없으면 "")
    private ResultActions myReservations(String query) throws Exception {
        return mvc.perform(get("/api/v1/reservations/me" + query)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }

    // 로그인한 회원(토큰)으로 내 예매 상세 조회
    private ResultActions myReservationDetail(Long reservationId) throws Exception {
        return mvc.perform(get("/api/v1/reservations/me/" + reservationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }

    // 로그인 한 회원(토큰)으로 내 예매 취소
    private ResultActions cancelMyReservation(Long reservationId) throws Exception {
        return mvc.perform(patch("/api/v1/reservations/me/" + reservationId + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }
}

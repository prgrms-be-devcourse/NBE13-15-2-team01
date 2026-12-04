package com.team01.ticketing.reservation;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.reservation.dto.ReservationCreateRequest;
import com.team01.ticketing.reservation.dto.ReservationResponse;
import com.team01.ticketing.reservation.repository.ReservationSeatRepository;
import com.team01.ticketing.reservation.service.ReservationFacade;
import com.team01.ticketing.reservation.service.ReservationService;
import com.team01.ticketing.support.ConcurrentRunner;
import com.team01.ticketing.support.RedisTestSupport;
import com.team01.ticketing.support.TestClocks;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mockingDetails;

// 스위치를 켜고 실제 레디스와 DB로 좌석 문지기를 확인
// 예매가 실제로 커밋돼야 해서 테스트 트랜잭션 없이 실행하고, 앞뒤로 정리 SQL을 돌림
@Sql({"/sql/reservation-cleanup.sql", "/sql/reservation-fixture.sql", "/sql/reservation-concurrency-members.sql"})
@Sql(scripts = "/sql/reservation-cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class SeatGateRedisTest extends RedisTestSupport {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final String GATE_KEY_PREFIX = "ticketing:seat-gate:";
    private static final Long MEMBER = 1L;
    private static final Long OTHER_MEMBER = 2L;
    private static final Long SCHEDULE = 1L;
    private static final Long CLOSED_SCHEDULE = 2L;
    private static final Long SEAT_A1 = 1L;
    private static final Long CLOSED_SEAT = 3L;

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock testClock() {
            return TestClocks.fixedAt(NOW);
        }
    }

    @Autowired
    ReservationFacade reservationFacade;
    @Autowired
    ReservationSeatRepository reservationSeatRepository;
    @MockitoSpyBean
    ReservationService reservationService;

    @Test
    @DisplayName("다른 요청이 잡고 있는 좌석이면 서비스에 가기 전에 SEAT_ALREADY_RESERVED로 거절된다")
    void rejectedWhileHeld() {
        redis.opsForValue().set(GATE_KEY_PREFIX + SEAT_A1, "other-request", Duration.ofSeconds(5));

        assertThatThrownBy(() -> reserve(MEMBER, SCHEDULE, SEAT_A1))
                .satisfies(this::assertSeatAlreadyReserved);
        assertThat(mockingDetails(reservationService).getInvocations()).isEmpty();
    }

    @Test
    @DisplayName("취소 직후 다른 회원이 같은 좌석을 바로 예매할 수 있다")
    void reReserveRightAfterCancel() {
        ReservationResponse reserved = reserve(MEMBER, SCHEDULE, SEAT_A1);
        reservationFacade.cancelMyReservation(MEMBER, reserved.reservationId());

        assertThatCode(() -> reserve(OTHER_MEMBER, SCHEDULE, SEAT_A1)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("예매가 실패해도 잡았던 좌석 키를 해제한다")
    void releasedAfterFailure() {
        assertThatThrownBy(() -> reserve(MEMBER, CLOSED_SCHEDULE, CLOSED_SEAT))
                .isInstanceOf(BusinessException.class);

        assertThat(redis.hasKey(GATE_KEY_PREFIX + CLOSED_SEAT)).isFalse();
    }

    @Test
    @DisplayName("회원 10명이 같은 좌석을 동시에 예매하면 1명만 성공하고, 서비스까지 간 요청 수를 출력한다")
    void sameSeatAtOnceWithGate() throws InterruptedException {
        List<Exception> failures = reserveAtOnce(LongStream.rangeClosed(1, 10).boxed().toList());

        assertThat(failures).hasSize(9).allSatisfy(this::assertSeatAlreadyReserved);
        assertThat(reservationSeatRepository.findByScheduleIdAndActiveSeatIdIsNotNull(SCHEDULE)).hasSize(1);
        System.out.printf("서비스까지 간 요청: %d / 10%n", mockingDetails(reservationService).getInvocations().size());
    }

    private ReservationResponse reserve(Long memberId, Long scheduleId, Long seatId) {
        return reservationFacade.reserve(memberId, new ReservationCreateRequest(scheduleId, List.of(seatId)));
    }

    // 회원마다 같은 좌석 예매를 한 번에 출발시키고, 실패한 요정의 예외를 모아 돌려줌
    private List<Exception> reserveAtOnce(List<Long> memberIds) throws InterruptedException {
        return ConcurrentRunner.runAtOnce(memberIds, memberId -> reserve(memberId, SCHEDULE, SEAT_A1));
    }

    private void assertSeatAlreadyReserved(Throwable e) {
        assertThat(e).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.SEAT_ALREADY_RESERVED);
    }
}

package com.team01.ticketing.reservation;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.reservation.dto.ReservationCreateRequest;
import com.team01.ticketing.reservation.repository.ReservationSeatRepository;
import com.team01.ticketing.reservation.service.ReservationService;
import com.team01.ticketing.support.TestClocks;
import org.apache.catalina.Executor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.jdbc.Sql;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

// 동시 요청은 각자 다른 트랜잭션이라 커밋된 데이터만 서로 보임 -> 실제 커밋되게 테스트 트랜잭션 없이 실행, 정리는 cleanup.sql
@SpringBootTest
@Sql({"/sql/reservation-cleanup.sql", "/sql/reservation-fixture.sql", "/sql/reservation-concurrency-members.sql"})
@Sql(scripts = "/sql/reservation-cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ReservationConcurrencyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final Long MEMBER = 1L;
    private static final Long SCHEDULE = 1L;
    private static final Long SEAT_A1 = 1L;
    private static final Long SEAT_A2 = 2L;
    private static final Long SEAT_A3 = 4L;
    private static final Long SEAT_A4 = 5L;

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock testClock() {
            return TestClocks.fixedAt(NOW);
        }
    }

    @Autowired
    ReservationService reservationService;
    @Autowired
    ReservationSeatRepository reservationSeatRepository;

    @Test
    @DisplayName("회원 10명이 같은 좌석을 동시에 예매해도 1명만 성공하고 나머지는 SEAT_ALREADY_RESERVED")
    void sameSeatAtOnce() throws InterruptedException {
        List<Attempt> attempts = LongStream.rangeClosed(1, 10)
                .mapToObj(memberId -> new Attempt(memberId, List.of(SEAT_A1)))
                .toList();

        List<Exception> failures = reserveAtOnce(attempts);

        assertThat(failures).hasSize(9)
                .allSatisfy(e -> assertErrorCode(e, ErrorCode.SEAT_ALREADY_RESERVED));
        assertThat(reservationSeatRepository.findByScheduleIdAndActiveSeatIdIsNotNull(SCHEDULE)).hasSize(1);
    }

    @Test
    @DisplayName("한 회원이 좌석 4개를 1석씩 동시에 예매해도 3매까지만 성공하고 나머지는 TICKET_LIMIT_EXCEEDED")
    void ticketLimitAtOnce() throws InterruptedException {
        List<Attempt> attempts = Stream.of(SEAT_A1, SEAT_A2, SEAT_A3, SEAT_A4)
                .map(seatId -> new Attempt(MEMBER, List.of(seatId)))
                .toList();

        List<Exception> failures = reserveAtOnce(attempts);

        assertThat(failures).singleElement()
                .satisfies(e -> assertErrorCode(e, ErrorCode.TICKET_LIMIT_EXCEEDED));
        assertThat(reservationSeatRepository.countByMemberIdAndScheduleIdAndActiveSeatIdIsNotNull(MEMBER, SCHEDULE)).isEqualTo(3);
    }

    private record Attempt(Long memberId, List<Long> seatIds) {
    }

    // 요청들을 한 번에 출발시켜 동시에 예매하고, 실패한 요청의 예외를 모아 돌려줌
    private List<Exception> reserveAtOnce(List<Attempt> attempts) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(attempts.size());
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(attempts.size());
        List<Exception> failures = Collections.synchronizedList(new ArrayList<>());

        for (Attempt attempt : attempts) {
            executor.submit(() -> {
                try {
                    start.await();
                    reservationService.reserve(attempt.memberId(),
                            new ReservationCreateRequest(SCHEDULE, attempt.seatIds()));
                } catch (Exception e) {
                    failures.add(e);
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        executor.shutdown();
        return failures;
    }

    private void assertErrorCode(Exception e, ErrorCode expected) {
        assertThat(e).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) e).getErrorCode()).isEqualTo(expected);
    }
}

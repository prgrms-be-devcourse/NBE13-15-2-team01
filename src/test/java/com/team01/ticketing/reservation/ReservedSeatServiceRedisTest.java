package com.team01.ticketing.reservation;

import com.team01.ticketing.reservation.dto.ReservationCreateRequest;
import com.team01.ticketing.reservation.dto.ReservationResponse;
import com.team01.ticketing.reservation.service.ReservationFacade;
import com.team01.ticketing.reservation.service.ReservedSeatService;
import com.team01.ticketing.support.RedisTestSupport;
import com.team01.ticketing.support.TestClocks;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 스위치를 켜고 실제 레디스와 DB로 잡힌 좌석 캐시를 확인
// 예매가 실제로 커밋돼야 해서 테스트 트랜잭션 없이 실행하고, 앞뒤로 정리 SQL을 돌림
@Sql({"/sql/reservation-cleanup.sql", "/sql/reservation-fixture.sql"})
@Sql(scripts = "/sql/reservation-cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class ReservedSeatServiceRedisTest extends RedisTestSupport {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final Long MEMBER = 1L;
    private static final Long SCHEDULE = 1L;
    private static final Long SEAT_A1 = 1L;

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock testClock() {
            return TestClocks.fixedAt(NOW);
        }
    }

    @Autowired
    ReservedSeatService reservedSeatService;
    @Autowired
    ReservationFacade reservationFacade;
    @Autowired
    EntityManagerFactory entityManagerFactory;

    @Test
    @DisplayName("같은 회차를 100번 조회해도 잡힌 좌석 SQL은 처음 1번만 실행된다")
    void cachedAfterFirstLoad() {
        Statistics statistics = statistics();
        statistics.clear();

        for (int i = 0; i < 100; i++) {
            reservedSeatService.getReservedSeatIds(SCHEDULE);
        }

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("예매하면 커밋 뒤 캐시가 지워져서 다음 조회에 새로 잡힌 좌석이 보인다")
    void evictedAfterReserve() {
        reservedSeatService.getReservedSeatIds(SCHEDULE);

        reservationFacade.reserve(MEMBER, new ReservationCreateRequest(SCHEDULE, List.of(SEAT_A1)));

        assertThat(reservedSeatService.getReservedSeatIds(SCHEDULE)).containsExactly(SEAT_A1);
    }

    @Test
    @DisplayName("취소하면 커밋 뒤 캐시가 지워져서 다음 조회에 좌석이 다시 빈다")
    void evictedAfterCancel() {
        ReservationResponse reserved = reservationFacade.reserve(MEMBER,
                new ReservationCreateRequest(SCHEDULE, List.of(SEAT_A1)));
        reservedSeatService.getReservedSeatIds(SCHEDULE);

        reservationFacade.cancelMyReservation(MEMBER, reserved.reservationId());

        assertThat(reservedSeatService.getReservedSeatIds(SCHEDULE)).isEmpty();
    }

    private Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }
}

package com.team01.ticketing.reservation;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.reservation.dto.ReservationCreateRequest;
import com.team01.ticketing.reservation.guard.MemberLock;
import com.team01.ticketing.reservation.repository.ReservationSeatRepository;
import com.team01.ticketing.reservation.service.ReservationFacade;
import com.team01.ticketing.support.ConcurrentRunner;
import com.team01.ticketing.support.FixedClockConfig;
import com.team01.ticketing.support.RedisTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// 스위치를 켜고 실제 레디스와 DB로 회원 분산 락을 확인
// 예매가 실제로 커밋돼야 해서 테스트 트랜잭션 없이 실행하고, 앞뒤로 정리 SQL을 돌림
@Import(FixedClockConfig.class)
@Sql({"/sql/reservation-cleanup.sql", "/sql/reservation-fixture.sql"})
@Sql(scripts = "/sql/reservation-cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MemberLockRedisTest extends RedisTestSupport {

    private static final Long MEMBER = 1L;
    private static final Long SCHEDULE = 1L;
    private static final Long SEAT_A1 = 1L;
    private static final Long SEAT_A2 = 2L;
    private static final Long SEAT_A3 = 4L;
    private static final Long SEAT_A4 = 5L;

    @Autowired
    MemberLock memberLock;
    @Autowired
    ReservationFacade reservationFacade;
    @Autowired
    ReservationSeatRepository reservationSeatRepository;

    @Test
    @DisplayName("같은 회원 락은 앞 요청이 풀면 기다리던 요청이 잡는다")
    void lockAfterPreviousUnlock() {
        memberLock.lock(MEMBER, "first");
        CompletableFuture.runAsync(() -> memberLock.unlock(MEMBER, "first"),
                CompletableFuture.delayedExecutor(200, TimeUnit.MILLISECONDS));

        assertThat(memberLock.lock(MEMBER, "second")).isTrue();
    }

    @Test
    @DisplayName("기다려도 락을 못 잡으면 false를 돌려준다")
    void giveUpAfterWait() {
        memberLock.lock(MEMBER, "first");

        assertThat(memberLock.lock(MEMBER, "second")).isFalse();
    }

    @Test
    @DisplayName("같은 회원이 좌석 4개를 1석씩 동시에 예매해도 3매까지만 성공하고 나머지는 TICKET_LIMIT_EXCEEDED")
    void ticketLimitAtOnceWithMemberLock() throws InterruptedException {
        List<Exception> failures = ConcurrentRunner.runAtOnce(List.of(SEAT_A1, SEAT_A2, SEAT_A3, SEAT_A4),
                seatId -> reservationFacade.reserve(MEMBER, new ReservationCreateRequest(SCHEDULE, List.of(seatId))));

        assertThat(failures).singleElement().satisfies(e -> {
            assertThat(e).isInstanceOf(BusinessException.class);
            assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.TICKET_LIMIT_EXCEEDED);
        });
        assertThat(reservationSeatRepository.countByMemberIdAndScheduleIdAndActiveSeatIdIsNotNull(MEMBER, SCHEDULE))
                .isEqualTo(3);
    }
}

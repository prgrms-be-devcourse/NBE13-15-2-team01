package com.team01.ticketing.reservation;

import com.team01.ticketing.reservation.entity.Reservation;
import com.team01.ticketing.reservation.entity.ReservationSeat;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.reservation.repository.ReservationRepository;
import com.team01.ticketing.reservation.repository.ReservationSeatRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Sql("/sql/reservation-fixture.sql")
class ReservationRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);
    private static final Long MEMBER_1 = 1L, MEMBER_2 = 2L;
    private static final Long SCHEDULE = 1L;
    private static final Long SEAT_A1 = 1L, SEAT_A2 = 2L;
    private static final Long SEAT_A3 = 4L;
    private static final Long SEAT_A4 = 5L;
    // 서비스에서 쓸 정렬과 같게: 예매 시각 최신순, 같으면 ID 큰 순
    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "reservedAt", "id");

    @Autowired
    ReservationRepository reservationRepository;

    @Autowired
    ReservationSeatRepository reservationSeatRepository;

    @Test
    @DisplayName("같은 좌석을 두 번 예매하면 UNIQUE 제약으로 실패한다")
    void duplicateSeatReservationFails(){
        reservationRepository.saveAndFlush(Reservation.create(MEMBER_1, SCHEDULE, List.of(SEAT_A1), NOW));

        assertThatThrownBy(() ->
                reservationRepository.saveAndFlush(Reservation.create(MEMBER_2, SCHEDULE, List.of(SEAT_A1), NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("예매를 취소하면 같은 좌석을 다시 예매할 수 있다")
    void canReserveAgainAfterCancel() {
        Reservation first = reservationRepository.saveAndFlush(
                Reservation.create(MEMBER_1, SCHEDULE, List.of(SEAT_A1, SEAT_A2), NOW));

        first.cancel(NOW);
        reservationRepository.flush();
        reservationRepository.saveAndFlush(Reservation.create(MEMBER_2, SCHEDULE, List.of(SEAT_A1), NOW));

        assertThat(reservedSeatIds()).containsExactly(SEAT_A1);
        assertThat(reservationSeatRepository.countByMemberIdAndScheduleIdAndActiveSeatIdIsNotNull(MEMBER_1, SCHEDULE))
                .isZero();
    }

    @Test
    @DisplayName("내 예매 목록은 본인 예매만 최신순으로, 예매 시각이 같으면 나중에 생긴 순으로 조회된다")
    void findMyReservationsLatestFirst() {
        Reservation oldest = save(MEMBER_1, SEAT_A1, NOW.minusHours(2));
        Reservation sameTimeFirst = save(MEMBER_1, SEAT_A2, NOW.minusHours(1));
        Reservation sameTimeLater = save(MEMBER_1, SEAT_A3, NOW.minusHours(1));
        save(MEMBER_2, SEAT_A4, NOW);

        Page<Reservation> page = reservationRepository.findByMemberId(MEMBER_1, PageRequest.of(0, 10, LATEST_FIRST));

        assertThat(page.getContent()).extracting(Reservation::getId)
                .containsExactly(sameTimeLater.getId(), sameTimeFirst.getId(), oldest.getId());
    }

    @Test
    @DisplayName("상태를 지정하면 그 상태의 예매만 조회된다")
    void findMyReservationsByStatus() {
        Reservation canceled = save(MEMBER_1, SEAT_A1, NOW.minusHours(2));
        Reservation confirmed = save(MEMBER_1, SEAT_A2, NOW.minusHours(1));

        canceled.cancel(NOW);
        reservationRepository.flush();

        Page<Reservation> page = reservationRepository.findByMemberIdAndStatus(
                MEMBER_1, ReservationStatus.CONFIRMED, PageRequest.of(0, 10, LATEST_FIRST));

        assertThat(page.getContent()).extracting(Reservation::getId)
                .containsExactly(confirmed.getId());
    }

    @Test
    @DisplayName("예매 번호로 찾을 때 본인 예매만 찾아지고, 다른 회원의 예매는 찾아지지 않는다")
    void findMyReservationById() {
        Reservation mine = save(MEMBER_1, SEAT_A1, NOW);

        assertThat(reservationRepository.findByMemberIdAndId(MEMBER_1, mine.getId())).isPresent();
        assertThat(reservationRepository.findByMemberIdAndId(MEMBER_2, mine.getId())).isEmpty();
    }

    private List<Long> reservedSeatIds() {
        return reservationSeatRepository.findByScheduleIdAndActiveSeatIdIsNotNull(SCHEDULE).stream()
                .map(ReservationSeat::getSeatId)
                .toList();
    }

    private Reservation save(Long memberId, Long seatId, LocalDateTime reservedAt) {
        return reservationRepository.saveAndFlush(Reservation.create(memberId, SCHEDULE, List.of(seatId), reservedAt));
    }
}

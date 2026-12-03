package com.team01.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import com.team01.ticketing.reservation.service.ReservationPolicy;
import com.team01.ticketing.support.TestClocks;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ReservationPaymentPolicyTest {

    private static final LocalDateTime RESERVED_AT = LocalDateTime.of(2026, 12, 1, 12, 0);

    private final ReservationPolicy policy = new ReservationPolicy(TestClocks.fixedAt(RESERVED_AT));

    @Test
    @DisplayName("결제 마감은 예매 시각 15분 뒤이다")
    void paymentDeadline() {
        assertThat(ReservationPolicy.paymentDeadline(RESERVED_AT)).isEqualTo(RESERVED_AT.plusMinutes(15));
    }

    @Test
    @DisplayName("마감 직전까지는 만료가 아니고 마감 정각부터 만료이다")
    void paymentExpiryBoundary() {
        assertThat(policy.isPaymentExpired(RESERVED_AT, RESERVED_AT.plusMinutes(15).minusSeconds(1))).isFalse();
        assertThat(policy.isPaymentExpired(RESERVED_AT, RESERVED_AT.plusMinutes(15))).isTrue();
    }
}

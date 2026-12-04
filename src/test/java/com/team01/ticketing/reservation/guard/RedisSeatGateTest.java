package com.team01.ticketing.reservation.guard;

import com.team01.ticketing.global.redis.RedisLockClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

// 레디스가 응답하지 않을 때 문지기가 예매를 막지 않는지 확인
class RedisSeatGateTest {

    private static final List<Long> SEATS = List.of(1L, 2L);
    private static final String TOKEN = "token";
    private static final RedisConnectionFailureException REDIS_DOWN = new RedisConnectionFailureException("레디스 연결 실패");

    private RedisLockClient lockClient;
    private RedisSeatGate seatGate;

    @BeforeEach
    void setUp() {
        lockClient = mock(RedisLockClient.class);
        seatGate = new RedisSeatGate(lockClient);
    }

    @Test
    @DisplayName("레디스 확인에 실패하면 통과시켜서 DB 확인에 맡긴다")
    void acquireWhenRedisDown() {
        given(lockClient.tryLockAll(anyList(), anyString(), any(Duration.class))).willThrow(REDIS_DOWN);

        assertThat(seatGate.tryAcquire(SEATS, TOKEN)).isTrue();
    }

    @Test
    @DisplayName("레디스 해제에 실패해도 예외 없이 지나간다")
    void releaseWhenRedisDown() {
        willThrow(REDIS_DOWN).given(lockClient).unlockAll(anyList(), anyString());

        assertThatCode(()->seatGate.release(SEATS, TOKEN)).doesNotThrowAnyException();
    }
}

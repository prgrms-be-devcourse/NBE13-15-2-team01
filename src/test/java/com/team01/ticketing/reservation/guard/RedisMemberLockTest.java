package com.team01.ticketing.reservation.guard;

import com.team01.ticketing.global.redis.RedisLockClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

// 레디스가 응답하지 않을 때 회원 락이 예매를 막지 않는지 확인
class RedisMemberLockTest {

    private static final Long MEMBER = 1L;
    private static final String TOKEN = "token";
    private static final RedisConnectionFailureException REDIS_DOWN = new RedisConnectionFailureException("레디스 연결 실패");

    private RedisLockClient lockClient;
    private RedisMemberLock memberLock;

    @BeforeEach
    void setUp() {
        lockClient = mock(RedisLockClient.class);
        memberLock = new RedisMemberLock(lockClient);
    }

    @Test
    @DisplayName("레디스 확인에 실패하면 false를 돌려줘서 DB 회원 잠금에 맡긴다")
    void lockWhenRedisDown() {
        given(lockClient.tryLock(anyString(), anyString(), any(Duration.class))).willThrow(REDIS_DOWN);

        assertThat(memberLock.lock(MEMBER, TOKEN)).isFalse();
    }

    @Test
    @DisplayName("레디스 해제에 실패해도 예외 없이 지나간다")
    void unlockWhenRedisDown() {
        willThrow(REDIS_DOWN).given(lockClient).unlock(anyString(), anyString());

        assertThatCode(() -> memberLock.unlock(MEMBER, TOKEN)).doesNotThrowAnyException();
    }
}

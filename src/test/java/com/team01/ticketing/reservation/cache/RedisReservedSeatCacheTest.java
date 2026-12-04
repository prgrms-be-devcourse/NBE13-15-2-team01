package com.team01.ticketing.reservation.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

// 레디스가 응답하지 않을 때 캐시가 예외 없이 우회하는지 확인
class RedisReservedSeatCacheTest {

    private static final Long SCHEDULE = 1L;
    private static final RedisConnectionFailureException REDIS_DOWN = new RedisConnectionFailureException("레디스 연결 실패");

    private StringRedisTemplate redis;
    private ValueOperations<String, String> valueOperations;
    private RedisReservedSeatCache cache;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        given(redis.opsForValue()).willReturn(valueOperations);
        cache = new RedisReservedSeatCache(redis);
    }

    @Test
    @DisplayName("레디스 조회에 실패하면 캐시에 없는 것으로 보고 빈 값을 돌려준다")
    void getWhenRedisDown() {
        given(valueOperations.get(anyString())).willThrow(REDIS_DOWN);

        assertThat(cache.get(SCHEDULE)).isEmpty();
    }

    @Test
    @DisplayName("레디스 저장에 실패해도 예외 없이 지나간다")
    void putWhenRedisDown() {
        willThrow(REDIS_DOWN).given(valueOperations).set(anyString(), anyString(), any(Duration.class));

        assertThatCode(() -> cache.put(SCHEDULE, Set.of(1L))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("레디스 삭제에 실패해도 예외 없이 지나간다")
    void evictWhenRedisDown() {
        given(redis.delete(anyString())).willThrow(REDIS_DOWN);

        assertThatCode(() -> cache.evict(SCHEDULE)).doesNotThrowAnyException();
    }
}

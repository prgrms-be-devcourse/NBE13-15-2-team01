package com.team01.ticketing.global.redis;

import com.team01.ticketing.support.RedisTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 실제 레디스로 여러 키 잠금과 해제를 확인
class RedisLockClientTest extends RedisTestSupport {

    private static final Duration TTL = Duration.ofSeconds(5);
    private static final String KEY_1 = "test:lock:1";
    private static final String KEY_2 = "test:lock:2";
    private static final String KEY_3 = "test:lock:3";

    @Autowired
    RedisLockClient lockClient;

    @Test
    @DisplayName("다른 토큰이 잡은 키는 잡을 수 없다")
    void lockedKeyRejected() {
        lockClient.tryLockAll(List.of(KEY_1), "first", TTL);

        assertThat(lockClient.tryLockAll(List.of(KEY_1), "second", TTL)).isFalse();
    }

    @Test
    @DisplayName("키 중 하나라도 잡혀 있으면 실패하고 나머지 키도 남지 않는다")
    void noKeyLeftAfterFailure() {
        lockClient.tryLockAll(List.of(KEY_2), "first", TTL);

        boolean locked = lockClient.tryLockAll(List.of(KEY_1, KEY_2, KEY_3), "second", TTL);

        assertThat(locked).isFalse();
        assertThat(redis.hasKey(KEY_1)).isFalse();
        assertThat(redis.hasKey(KEY_3)).isFalse();
    }

    @Test
    @DisplayName("잠근 키에는 만료 시간이 걸린다")
    void lockedWithTtl() {
        lockClient.tryLockAll(List.of(KEY_1), "first", TTL);

        assertThat(redis.getExpire(KEY_1)).isPositive();
    }

    @Test
    @DisplayName("다른 토큰으로는 해제할 수 없다")
    void unlockWithOtherTokenIgnored() {
        lockClient.tryLockAll(List.of(KEY_1), "first", TTL);

        lockClient.unlockAll(List.of(KEY_1), "second");

        assertThat(redis.opsForValue().get(KEY_1)).isEqualTo("first");
    }

    @Test
    @DisplayName("해제하면 같은 키를 바로 다시 잡을 수 있다")
    void relockAfterUnlock() {
        lockClient.tryLockAll(List.of(KEY_1), "first", TTL);
        lockClient.unlockAll(List.of(KEY_1), "first");

        assertThat(lockClient.tryLockAll(List.of(KEY_1), "second", TTL)).isTrue();
    }
}

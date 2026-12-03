package com.team01.ticketing.global.redis;

import com.team01.ticketing.support.RedisTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RedisConnectionTest extends RedisTestSupport {

    @Test
    @DisplayName("레디스에 값을 넣으면 같은 키로 꺼낼 수 있고, 만료 시간이 지나면 사라진다")
    void setGetAndExpire() throws InterruptedException {
        redis.opsForValue().set("ticketing:test:hello", "world", Duration.ofSeconds(1));

        assertThat(redis.opsForValue().get("ticketing:test:hello")).isEqualTo("world");

        Thread.sleep(1100);
        assertThat(redis.opsForValue().get("ticketing:test:hello")).isNull();
    }
}
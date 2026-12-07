package com.team01.ticketing.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

// 레디스 테스트 공통 부모: 스위치를 켜고 테스트 전용 DB(1번)를 씀
// 레디스가 안 떠 있으면 건너뛰고, 떠 있으면 테스트마다 1번 DB를 비우고 시작
@SpringBootTest(properties = {"ticketing.redis.enabled=true", "spring.data.redis.database=1"})
public abstract class RedisTestSupport {

    @Autowired
    protected StringRedisTemplate redis;

    @BeforeEach
    protected void requireCleanRedis() {
        assumeTrue(isRedisUp(), "레디스가 실행 중이 아니라 건너뜀");
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    private boolean isRedisUp() {
        try {
            return "PONG".equals(redis.execute((RedisCallback<String>) RedisConnection::ping));
        } catch (Exception e) {
            return false;
        }
    }
}

package com.team01.ticketing.global.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

// 레디스 키를 잠금처럼 쓰는 도구: 키가 전부 없을 때만 한 번에 넣고, 값이 내 토큰일 때만 지움
@Component
@RequiredArgsConstructor
public class RedisLockClient {

    // 하나라도 있으면 아무것도 안 넣고 0, 전부 비어 있으면 전부 넣고 1
    private static final RedisScript<Long> LOCK_ALL_SCRIPT = RedisScript.of("""
            for i = 1, #KEYS do
                if redis.call('exists', KEYS[i]) == 1 then return 0 end
            end
            for i = 1, #KEYS do
                redis.call('set', KEYS[i], ARGV[1], 'PX', ARGV[2])
            end
            return 1
            """, Long.class);

    // 키마다 값이 내 토큰일 때만 지움
    private static final RedisScript<Long> UNLOCK_ALL_SCRIPT = RedisScript.of("""
            local deleted = 0
            for i = 1, #KEYS do
                if redis.call('get', KEYS[i]) == ARGV[1] then
                    deleted = deleted + redis.call('del', KEYS[i])
                end
            end
            return deleted
            """, Long.class);

    private final StringRedisTemplate redis;

    // 만료 시간은 해제 전에 서버가 죽었을 때 대비
    public boolean tryLockAll(List<String> keys, String token, Duration ttl) {
        Long locked = redis.execute(LOCK_ALL_SCRIPT, keys, token, String.valueOf(ttl.toMillis()));
        return Long.valueOf(1L).equals(locked);
    }

    public void unlockAll(List<String> keys, String token) {
        redis.execute(UNLOCK_ALL_SCRIPT, keys, token);
    }

    // 키 하나짜리 잠금 (회원 락)
    public boolean tryLock(String key, String token, Duration ttl) {
        return tryLockAll(List.of(key), token, ttl);
    }

    public void unlock(String key, String token) {
        unlockAll(List.of(key), token);
    }
}

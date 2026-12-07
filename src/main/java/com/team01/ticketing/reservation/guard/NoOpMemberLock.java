package com.team01.ticketing.reservation.guard;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// 스위치가 꺼져 있을 때 쓰는 구현체: 항상 통과시켜 같은 회원 확인을 DB 회원 잠금에 맡김
@Component
@ConditionalOnProperty(name = "ticketing.redis.enabled", havingValue = "false", matchIfMissing = true)
class NoOpMemberLock implements MemberLock {

    @Override
    public boolean lock(Long memberId, String token) {
        return true;
    }

    @Override
    public void unlock(Long memberId, String token) {
    }
}

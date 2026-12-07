package com.team01.ticketing.reservation.guard;

// 같은 회원의 동시 예매를 하나씩 들어가게 함
public interface MemberLock {

    // 앞 요청이 풀 때까지 기다렸다 잡으면 true, 기다려도 못 잡으면 false
    boolean lock(Long memberId, String token);

    // 내 토큰으로 잡은 락만 풂
    void unlock(Long memberId, String token);
}

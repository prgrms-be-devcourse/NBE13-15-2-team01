package com.team01.ticketing.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.LocalDateTime;

// 스프링 테스트 공통 고정 시계: 앱의 Clock 빈 대신 2026-12-01 12:00(서울)에 멈춘 시계를 씀
@TestConfiguration
public class FixedClockConfig {

    public static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);

    @Bean
    @Primary
    Clock testClock() {
        return TestClocks.fixedAt(NOW);
    }
}

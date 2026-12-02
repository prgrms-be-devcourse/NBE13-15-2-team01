package com.team01.ticketing.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// @Scheduled 메서드가 실제로 실행되도록 스케줄링 기능을 켬.
@Configuration
@EnableScheduling
public class SchedulingConfig {
}

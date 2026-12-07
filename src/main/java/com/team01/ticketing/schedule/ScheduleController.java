package com.team01.ticketing.schedule;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "공연 회차")
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping("/api/v1/performances/{performanceId}/schedules")
    @Operation(summary = "공연별 회차 목록 조회")
    public List<Schedule> getSchedules(@PathVariable @Positive Long performanceId) {
        return scheduleService.getSchedules(performanceId);
    }

    @PostMapping("/api/v1/performances/{performanceId}/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "공연 회차 등록", description = "좌석 배치를 함께 보내면 A1부터 행별로 좌석을 생성합니다.")
    public Schedule createSchedule(@PathVariable @Positive Long performanceId,
                                   @Valid @RequestBody ScheduleCreateRequest request) {
        return scheduleService.createSchedule(performanceId, request);
    }

    @PutMapping("/api/v1/performances/{performanceId}/schedules/{scheduleId}")
    @Operation(summary = "회차 시작 일시와 상태 수정")
    public Schedule updateSchedule(@PathVariable @Positive Long performanceId, @PathVariable @Positive Long scheduleId,
                                   @Valid @RequestBody ScheduleUpdateRequest request) {
        return scheduleService.updateSchedule(performanceId, scheduleId, request);
    }

    @DeleteMapping("/api/v1/performances/{performanceId}/schedules/{scheduleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "예매 이력이 없는 회차와 좌석 삭제")
    public void deleteSchedule(@PathVariable @Positive Long performanceId, @PathVariable @Positive Long scheduleId) {
        scheduleService.deleteSchedule(performanceId, scheduleId);
    }
}

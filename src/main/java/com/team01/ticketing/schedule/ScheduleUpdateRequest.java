package com.team01.ticketing.schedule;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

public record ScheduleUpdateRequest(@NotNull LocalDateTime startAt, @NotNull ScheduleStatus status) {
}

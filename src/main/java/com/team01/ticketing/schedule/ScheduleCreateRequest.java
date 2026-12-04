package com.team01.ticketing.schedule;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record ScheduleCreateRequest(
        @NotNull LocalDateTime startAt,
        @NotNull ScheduleStatus status,
        @Schema(description = "생략하면 좌석 없이 회차만 등록합니다.")
        @Valid SeatLayout seatLayout) {

    public record SeatLayout(
            @NotNull @Positive @Max(26) Integer rows,
            @NotNull @Positive @Max(30) Integer seatsPerRow,
            @NotBlank @Size(max = 20) String grade,
            @NotNull @PositiveOrZero Integer price) {
    }
}

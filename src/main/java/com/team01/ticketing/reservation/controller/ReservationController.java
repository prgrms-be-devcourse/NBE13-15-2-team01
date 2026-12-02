package com.team01.ticketing.reservation.controller;

import com.team01.ticketing.reservation.dto.ReservationCreateRequest;
import com.team01.ticketing.reservation.dto.ReservationResponse;
import com.team01.ticketing.reservation.service.ReservationPolicy;
import com.team01.ticketing.reservation.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "예매")
@RestController
@RequestMapping("/api/v1/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "예매 생성", description = "회차와 좌석(최대 " + ReservationPolicy.MAX_SEATS_PER_SCHEDULE + "석)을 골라 좌석을 잡습니다. 결제 대기(PENDING) 상태로 생성되며 " + ReservationPolicy.PAYMENT_TIMEOUT_MINUTES + "분 안에 결제하지 않으면 자동 취소되어 좌석이 풀립니다. 하나라도 예매할 수 없으면 전체 실패합니다.")
    public ReservationResponse reserve(@AuthenticationPrincipal Long memberId,
                                       @Valid @RequestBody ReservationCreateRequest request) {
        return reservationService.reserve(memberId, request);
    }

    @GetMapping("/{reservationId}")
    @Operation(summary = "예매 조회", description = "내 예매의 상태(PENDING/CONFIRMED/CANCELED)와 결제 마감 시각(expiresAt)을 확인합니다.")
    public ReservationResponse getReservation(@AuthenticationPrincipal Long memberId,
                                              @PathVariable Long reservationId) {
        return reservationService.getReservation(memberId, reservationId);
    }
}

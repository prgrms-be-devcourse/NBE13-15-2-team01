package com.team01.ticketing.reservation.controller;

import com.team01.ticketing.reservation.dto.*;
import com.team01.ticketing.reservation.entity.ReservationStatus;
import com.team01.ticketing.reservation.service.ReservationFacade;
import com.team01.ticketing.reservation.service.ReservationPolicy;
import com.team01.ticketing.reservation.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
    private final ReservationFacade reservationFacade;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "예매 생성", description = "회차 시작 " + ReservationPolicy.BOOKING_OPEN_MONTHS_BEFORE + "개월 전 00:00부터 시작 전까지 예매할 수 있습니다. "
            + "회차와 좌석(최대 " + ReservationPolicy.MAX_SEATS_PER_SCHEDULE + "석)을 골라 좌석을 잡습니다. "
            + "결제 대기(PENDING) 상태로 생성되며 " + ReservationPolicy.PAYMENT_TIMEOUT_MINUTES + "분 안에 결제하지 않으면 자동 취소되어 좌석이 풀립니다. "
            + "하나라도 예매할 수 없으면 전체 실패합니다.")
    public ReservationResponse reserve(@AuthenticationPrincipal Long memberId,
                                       @Valid @RequestBody ReservationCreateRequest request) {
        return reservationFacade.reserve(memberId, request);
    }

    @GetMapping("/me")
    @Operation(summary = "내 예매 목록", description = "최신순으로 한 페이지 10개씩, 최대 "
            + ReservationService.MY_RESERVATIONS_MAX_PAGES + "페이지까지 조회합니다. "
            + "status를 주면 그 상태의 예매만, 없으면 전체 예매를 조회합니다.")
    public PageResponse<MyReservationResponse> getMyReservations(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(ReservationService.MY_RESERVATIONS_MAX_PAGES - 1) int page) {
        return reservationService.getMyReservations(memberId, status, page);
    }

    @GetMapping("/me/{reservationId}")
    @Operation(summary = "내 예매 상세", description = "내 예매 한 건의 공연, 회차, 좌석, 총액, 취소 일시를 조회합니다. "
            + "없거나 다른 회원의 예매면 404를 돌려줍니다.")
    public MyReservationDetailResponse getMyReservationDetail(@AuthenticationPrincipal Long memberId,
                                                              @PathVariable Long reservationId) {
        return reservationService.getMyReservationDetail(memberId, reservationId);
    }

    @PatchMapping("/me/{reservationId}/cancel")
    @Operation(summary = "내 예매 취소", description = "공연 시작 전까지 내 예매를 취소하고, 취소된 예매 상세를 돌려줍니다. "
            + "공연이 시작했거나 이미 취소한 예매면 409, 없거나 다른 회원의 예매면 404를 돌려줍니다.")
    public MyReservationDetailResponse cancelMyReservation(@AuthenticationPrincipal Long memberId,
                                                           @PathVariable Long reservationId){
        return reservationFacade.cancelMyReservation(memberId, reservationId);
    }
}

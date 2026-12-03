package com.team01.ticketing.payment;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.reservation.service.ReservationPolicy;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "결제")
@RestController
@RequestMapping("/api/v1/reservations/{reservationId}/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "모의 결제",
            description = "결제 대기(PENDING) 예매를 결제하면 예매가 확정(CONFIRMED)됩니다. 실제 결제는 일어나지 않으며 카드 형식만 검사합니다. 예매 후 "
                    + ReservationPolicy.PAYMENT_TIMEOUT_MINUTES + "분이 지나면 결제할 수 없고 예매가 취소됩니다.")
    public PaymentResponse pay(@Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
                               @PathVariable @Positive Long reservationId,
                               @Valid @RequestBody PaymentRequest request) {
        if (memberId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return paymentService.pay(memberId, reservationId, request);
    }
}

package com.team01.ticketing.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PaymentRequest(
        @Schema(description = "모의 카드번호 (숫자 16자리, 실제 카드 정보를 입력하지 마세요)", example = "1234567812345678")
        @NotBlank(message = "카드번호를 입력해 주세요.")
        @Pattern(regexp = "^\\d{16}$", message = "카드번호는 숫자 16자리로 입력해 주세요.")
        String cardNumber,

        @Schema(description = "유효기간 (MM/YY)", example = "12/30")
        @NotBlank(message = "유효기간을 입력해 주세요.")
        @Pattern(regexp = "^(0[1-9]|1[0-2])/\\d{2}$", message = "유효기간은 MM/YY 형식으로 입력해 주세요.")
        String expiry,

        @Schema(description = "CVC (숫자 3자리)", example = "123")
        @NotBlank(message = "CVC를 입력해 주세요.")
        @Pattern(regexp = "^\\d{3}$", message = "CVC는 숫자 3자리로 입력해 주세요.")
        String cvc) {

    @Override
    public String toString() {
        return "PaymentRequest[masked]";
    }
}

package com.team01.ticketing.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PasswordChangeRequest(
        // 로그인과 같은 기준
        @NotBlank(message = "현재 비밀번호를 입력해 주세요.")
        @Size(max = 64, message = "비밀번호는 64자를 초과할 수 없습니다.")
        String currentPassword,

        // 회원가입과 같은 규칙
        @NotBlank(message = "새 비밀번호를 입력해 주세요.")
        @Pattern(regexp = ValidationPatterns.PASSWORD,
                message = "비밀번호는 영문, 숫자, 특수문자로 8~64자여야 합니다.")
        String newPassword
) {
}

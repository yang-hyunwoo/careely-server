package com.careely.auth.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 앱과 웹에서 사용하는 이메일 로그인 요청이다.
 */
@Schema(description = "로그인 요청")
public record LoginRequest(
        @NotBlank
        @Schema(description = "이메일 아이디", example = "user@example.com",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String email,
        @NotBlank
        @Size(min = 8, max = 128)
        @Schema(description = "비밀번호", minLength = 8, maxLength = 128, accessMode = Schema.AccessMode.WRITE_ONLY,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String password
) {
    @Override
    public String toString() {
        return "LoginRequest[REDACTED]";
    }
}

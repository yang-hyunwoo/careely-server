package com.careely.auth.dto.response;

import com.careely.auth.token.AuthRole;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 로그인한 본인에게 제공하는 Auth 계정 정보다.
 */
@Schema(description = "현재 인증 계정")
public record CurrentAccountResponse(
    @Schema(description = "인증 계정 ID", example = "42", requiredMode = Schema.RequiredMode.REQUIRED)
    long accountId,
    @Schema(description = "로그인 이메일", example = "user@example.com", requiredMode = Schema.RequiredMode.REQUIRED)
    String email,
    @Schema(description = "현재 계정 역할", example = "ADMIN", requiredMode = Schema.RequiredMode.REQUIRED)
    AuthRole role
) {
}
